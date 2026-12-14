package server

import (
	"math/rand/v2"
	"net/http"
	"strconv"
	"time"
)

// The login screen shows a drifting wall of album covers from everyone on this server. Before login nothing may say
// whose music it is: only the pictures go out, shuffled together, by position (no ids, titles or names).
const wallSize = 40

// wallFiles is the current wall, as picture files; it changes at most every ten minutes, so visitors cannot make the server work.
func (s *Server) wallFiles() []string {
	s.wallMu.Lock()
	defer s.wallMu.Unlock()
	if s.wall != nil && time.Since(s.wallAt) < 10*time.Minute {
		return s.wall
	}
	var each [][]string
	for _, srv := range s.everyone() {
		ids, err := srv.St.WallCovers(wallSize)
		if err != nil {
			s.Log.Error("wall covers", "err", err)
			continue
		}
		var files []string
		for _, id := range ids {
			if p := imageFile(srv.Cfg.DataDir, id, 300); p != "" {
				files = append(files, p)
			}
		}
		each = append(each, files)
	}
	s.wall, s.wallAt = mixWall(each, wallSize), time.Now()
	return s.wall
}

// mixWall takes turns between people, so a big library does not fill the wall alone, then shuffles.
func mixWall(each [][]string, n int) []string {
	out := []string{}
	for i := 0; len(out) < n; i++ {
		added := false
		for _, files := range each {
			if i < len(files) && len(out) < n {
				out, added = append(out, files[i]), true
			}
		}
		if !added {
			break
		}
	}
	rand.Shuffle(len(out), func(a, b int) { out[a], out[b] = out[b], out[a] })
	return out
}

// everyone is this server and, with several users, all the others.
func (s *Server) everyone() []*Server {
	if s.hub == nil {
		return []*Server{s}
	}
	s.hub.mu.RLock()
	defer s.hub.mu.RUnlock()
	out := []*Server{s.hub.main.srv}
	for _, m := range s.hub.users {
		out = append(out, m.srv)
	}
	return out
}

func (s *Server) wallCount(w http.ResponseWriter, _ *http.Request) {
	jsonOK(w, map[string]int{"n": len(s.wallFiles())})
}

func (s *Server) wallImage(w http.ResponseWriter, r *http.Request) {
	files := s.wallFiles()
	i, err := strconv.Atoi(r.PathValue("i"))
	if err != nil || i < 0 || i >= len(files) {
		http.NotFound(w, r)
		return
	}
	w.Header().Set("Cache-Control", "private, max-age=600")
	if !serveImageFile(w, r, files[i]) {
		http.NotFound(w, r)
	}
}
