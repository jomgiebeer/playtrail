package server

import (
	"errors"
	"io"
	"mime"
	"net/http"
	"os"
	"path/filepath"
	"strings"

	"playtrail/internal/artwork"
	"playtrail/internal/store"
)

func (s *Server) curateErr(w http.ResponseWriter, what string, err error) {
	var ue store.UserError
	if errors.As(err, &ue) {
		jsonErr(w, 400, ue.Error())
		return
	}
	s.Log.Error(what, "err", err)
	jsonErr(w, 500, "Saving failed")
}

const maxUpload = 12 << 20

func isUserImageErr(msg string) bool {
	for _, p := range []string{
		"that is not a valid link",
		"username or password",
		"local host names",
		"private or local IP",
		"download failed",
		"the picture is too small",
		"the picture is too large",
		"WebP pictures",
	} {
		if strings.HasPrefix(msg, p) {
			return true
		}
	}
	return false
}

// setImage changes the picture of an artist or album: a pasted link, an uploaded file, or "search again".
func (s *Server) setImage(w http.ResponseWriter, r *http.Request) {
	kind, id := r.PathValue("kind"), pathID(r)
	if (kind != "artist" && kind != "album") || id <= 0 || s.Art == nil {
		jsonErr(w, 400, "This is not possible")
		return
	}
	var picture string
	var err error
	if mt, _, _ := mime.ParseMediaType(r.Header.Get("Content-Type")); mt == "multipart/form-data" {
		r.Body = http.MaxBytesReader(w, r.Body, maxUpload+1<<20)
		f, _, ferr := r.FormFile("file")
		if ferr != nil {
			jsonErr(w, 400, "Choose a file")
			return
		}
		s.RestoreMu.RLock()
		defer s.RestoreMu.RUnlock()
		defer f.Close()
		var raw []byte
		if raw, err = io.ReadAll(io.LimitReader(f, maxUpload)); err == nil {
			picture, err = s.Art.FromBytes(raw)
		}
	} else {
		var in struct {
			URL    string
			Search bool
		}
		if !decode(w, r, &in) {
			return
		}
		s.RestoreMu.RLock()
		defer s.RestoreMu.RUnlock()
		if in.Search {
			found, rerr := s.Art.Refresh(r.Context(), kind, id)
			if rerr != nil {
				jsonErr(w, 404, "Not found")
				return
			}
			if !found {
				jsonErr(w, 404, "No new picture found")
				return
			}
			s.Changed()
			jsonOK(w, map[string]any{"ok": true})
			return
		}
		picture, err = s.Art.FromURL(r.Context(), strings.TrimSpace(in.URL))
	}
	if err != nil {
		msg := "That is not a usable picture"
		if isUserImageErr(err.Error()) {
			msg = err.Error()
		}
		jsonErr(w, 400, msg)
		return
	}
	prev := s.St.Image(kind, id)
	if err := s.St.SetImage(kind, id, picture); err != nil {
		_ = os.RemoveAll(filepath.Join(s.Art.Dir, picture[:2], picture))
		jsonErr(w, 500, "Saving failed")
		return
	}
	if prev != "" && prev != picture {
		s.St.DeleteUnreferencedImage(s.Art.Dir, prev)
	}
	s.Changed()
	jsonOK(w, map[string]any{"ok": true, "image": picture})
}

func (s *Server) mergeArtist(w http.ResponseWriter, r *http.Request) {
	var in struct{ Into int64 }
	if !decode(w, r, &in) {
		return
	}
	s.RestoreMu.RLock()
	defer s.RestoreMu.RUnlock()
	fromID := pathID(r)
	oldImg := s.St.Image("artist", fromID)
	if err := s.St.MergeArtists(fromID, in.Into); err != nil {
		s.curateErr(w, "merge artists", err)
		return
	}
	if oldImg != "" && s.Art != nil {
		s.St.DeleteUnreferencedImage(s.Art.Dir, oldImg)
	}
	s.Changed()
	jsonOK(w, map[string]any{"ok": true, "into": in.Into})
}

// rename handles POST /api/v1/{artists,albums,tracks}/{id}/rename.
func (s *Server) rename(kind string) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		var in struct{ Name string }
		if !decode(w, r, &in) {
			return
		}
		s.RestoreMu.RLock()
		defer s.RestoreMu.RUnlock()
		if err := s.St.Rename(kind, pathID(r), in.Name); err != nil {
			s.curateErr(w, "rename "+kind, err)
			return
		}
		s.Changed()
		jsonOK(w, map[string]any{"ok": true})
	}
}

func (s *Server) splitArtist(w http.ResponseWriter, r *http.Request) {
	var in struct{ Names []string }
	if !decode(w, r, &in) {
		return
	}
	s.RestoreMu.RLock()
	defer s.RestoreMu.RUnlock()
	oldImg := s.St.Image("artist", pathID(r))
	ids, err := s.St.SplitArtist(pathID(r), in.Names)
	if err != nil {
		s.curateErr(w, "split artist", err)
		return
	}
	if oldImg != "" && s.Art != nil {
		s.St.DeleteUnreferencedImage(s.Art.Dir, oldImg)
	}
	s.Changed()
	jsonOK(w, map[string]any{"ok": true, "ids": ids})
}

// setAvatar replaces the logged-in user's profile picture with an uploaded JPEG, PNG or GIF.
func (s *Server) setAvatar(w http.ResponseWriter, r *http.Request) {
	if mt, _, _ := mime.ParseMediaType(r.Header.Get("Content-Type")); mt != "multipart/form-data" {
		jsonErr(w, 400, "Send the file as a form upload")
		return
	}
	r.Body = http.MaxBytesReader(w, r.Body, maxUpload+1<<20)
	f, _, ferr := r.FormFile("file")
	if ferr != nil {
		jsonErr(w, 400, "Choose a file")
		return
	}
	defer f.Close()
	s.RestoreMu.RLock()
	defer s.RestoreMu.RUnlock()
	imgDir := filepath.Join(s.Cfg.DataDir, "images")
	var picture string
	raw, err := io.ReadAll(io.LimitReader(f, maxUpload))
	if err == nil {
		picture, err = artwork.SaveBytes(imgDir, raw)
	}
	if err != nil {
		msg := "That is not a usable picture"
		if isUserImageErr(err.Error()) {
			msg = err.Error()
		}
		jsonErr(w, 400, msg)
		return
	}
	prev := s.St.Setting("avatar", "")
	if err := s.St.SetSetting("avatar", picture); err != nil {
		_ = os.RemoveAll(filepath.Join(imgDir, picture[:2], picture))
		jsonErr(w, 500, "Saving failed")
		return
	}
	if prev != "" && prev != picture {
		s.St.DeleteUnreferencedImage(imgDir, prev)
	}
	s.Changed()
	jsonOK(w, map[string]any{"ok": true, "avatar": picture})
}

// deleteAvatar removes the logged-in user's profile picture.
func (s *Server) deleteAvatar(w http.ResponseWriter, r *http.Request) {
	s.RestoreMu.RLock()
	defer s.RestoreMu.RUnlock()
	prev := s.St.Setting("avatar", "")
	if err := s.St.DeleteSetting("avatar"); err != nil {
		jsonErr(w, 500, "Deleting failed")
		return
	}
	if prev != "" {
		s.St.DeleteUnreferencedImage(filepath.Join(s.Cfg.DataDir, "images"), prev)
	}
	s.Changed()
	jsonOK(w, map[string]any{"ok": true})
}
