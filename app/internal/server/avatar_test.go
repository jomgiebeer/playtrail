package server

import (
	"bytes"
	"encoding/json"
	"image"
	"image/color"
	"image/png"
	"mime/multipart"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"testing"
)

func makeTestPNG(t *testing.T, w, h int, c color.RGBA) []byte {
	t.Helper()
	img := image.NewRGBA(image.Rect(0, 0, w, h))
	for y := 0; y < h; y++ {
		for x := 0; x < w; x++ {
			img.SetRGBA(x, y, c)
		}
	}
	var buf bytes.Buffer
	if err := png.Encode(&buf, img); err != nil {
		t.Fatal(err)
	}
	return buf.Bytes()
}

func uploadAvatar(t *testing.T, h http.Handler, cookie string, data []byte) (int, map[string]any) {
	t.Helper()
	var body bytes.Buffer
	mw := multipart.NewWriter(&body)
	fw, err := mw.CreateFormFile("file", "avatar.png")
	if err != nil {
		t.Fatal(err)
	}
	if _, err := fw.Write(data); err != nil {
		t.Fatal(err)
	}
	if err := mw.Close(); err != nil {
		t.Fatal(err)
	}
	r := httptest.NewRequest("POST", "/api/v1/avatar", &body)
	r.Header.Set("Content-Type", mw.FormDataContentType())
	r.Header.Set("X-Playtrail", "1")
	if cookie != "" {
		r.AddCookie(&http.Cookie{Name: cookieName, Value: cookie})
	}
	rr := httptest.NewRecorder()
	h.ServeHTTP(rr, r)
	var out map[string]any
	_ = json.Unmarshal(rr.Body.Bytes(), &out)
	return rr.Code, out
}

func TestAvatarUploadReplaceDeleteAndIsolation(t *testing.T) {
	dir := t.TempDir()
	h := newHub(t, dir)
	defer h.Close()

	// Unauthenticated requests are rejected and /api/v1/me hides avatar when LoginGate is true.
	if code, _ := uploadAvatar(t, h, "", makeTestPNG(t, 100, 100, color.RGBA{200, 20, 40, 255})); code != 401 {
		t.Fatalf("unauthenticated upload: got %d, want 401", code)
	}

	_, _, adminCookie := call(h, "POST", "/api/v1/login", `{"password":"main-password"}`, "", "")

	// Invalid or too-small images are rejected with 400.
	if code, _ := uploadAvatar(t, h, adminCookie, []byte("not an image")); code != 400 {
		t.Fatalf("garbage upload: got %d, want 400", code)
	}
	if code, _ := uploadAvatar(t, h, adminCookie, makeTestPNG(t, 32, 32, color.RGBA{10, 20, 30, 255})); code != 400 {
		t.Fatalf("tiny upload: got %d, want 400", code)
	}

	// Upload first valid avatar for admin (even though s.Art is nil).
	code, res := uploadAvatar(t, h, adminCookie, makeTestPNG(t, 128, 128, color.RGBA{230, 25, 66, 255}))
	if code != 200 {
		t.Fatalf("upload 1: got %d (%v)", code, res)
	}
	id1, _ := res["avatar"].(string)
	if id1 == "" {
		t.Fatalf("missing avatar id in response: %v", res)
	}

	// /api/v1/me exposes the avatar when logged in, and hides it when logged out.
	_, meBody, _ := call(h, "GET", "/api/v1/me", "", adminCookie, "")
	var me map[string]any
	_ = json.Unmarshal([]byte(meBody), &me)
	if me["avatar"] != id1 {
		t.Fatalf("/api/v1/me avatar = %v, want %s", me["avatar"], id1)
	}
	_, anonBody, _ := call(h, "GET", "/api/v1/me", "", "", "")
	var anon map[string]any
	_ = json.Unmarshal([]byte(anonBody), &anon)
	if anon["avatar"] != "" {
		t.Fatalf("logged-out /api/v1/me leaked avatar %v", anon["avatar"])
	}

	// Image file is served at /img/{id}/128.
	if imgCode, _, _ := call(h, "GET", "/img/"+id1+"/128", "", adminCookie, ""); imgCode != 200 {
		t.Fatalf("GET /img/%s/128: got %d, want 200", id1, imgCode)
	}

	// Replacing with a second avatar deletes the old image directory, and invalid upload does not overwrite it.
	code, res2 := uploadAvatar(t, h, adminCookie, makeTestPNG(t, 160, 100, color.RGBA{30, 120, 220, 255}))
	if code != 200 {
		t.Fatalf("upload 2: got %d (%v)", code, res2)
	}
	id2, _ := res2["avatar"].(string)
	if id2 == "" || id2 == id1 {
		t.Fatalf("unexpected second avatar id: %q", id2)
	}
	oldDir := filepath.Join(dir, "images", id1[:2], id1)
	if _, err := os.Stat(oldDir); !os.IsNotExist(err) {
		t.Fatalf("expected old avatar directory %s to be deleted, err=%v", oldDir, err)
	}
	if code, _ := uploadAvatar(t, h, adminCookie, []byte("bad")); code != 400 {
		t.Fatalf("bad overwrite: got %d", code)
	}
	_, meAfterBad, _ := call(h, "GET", "/api/v1/me", "", adminCookie, "")
	if !bytes.Contains([]byte(meAfterBad), []byte(id2)) {
		t.Fatalf("invalid upload altered current avatar: %s", meAfterBad)
	}

	// Multi-user isolation: bob has his own avatar and cannot access admin's image.
	if code, _, _ := call(h, "POST", "/api/v1/users", `{"name":"bob","password":"bob-password-1"}`, adminCookie, ""); code != 200 {
		t.Fatalf("create user bob: %d", code)
	}
	_, _, bobCookie := call(h, "POST", "/api/v1/login", `{"username":"bob","password":"bob-password-1"}`, "", "")
	if bobCookie == "" {
		t.Fatal("bob login failed")
	}
	code, bobRes := uploadAvatar(t, h, bobCookie, makeTestPNG(t, 100, 100, color.RGBA{40, 180, 90, 255}))
	if code != 200 {
		t.Fatalf("bob upload: got %d (%v)", code, bobRes)
	}
	bobID, _ := bobRes["avatar"].(string)
	if bobID == "" || bobID == id2 {
		t.Fatalf("unexpected bob avatar id: %q", bobID)
	}
	if code, _, _ := call(h, "GET", "/img/"+bobID+"/128", "", bobCookie, ""); code != 200 {
		t.Fatalf("bob own avatar image: %d", code)
	}
	if code, _, _ := call(h, "GET", "/img/"+id2+"/128", "", bobCookie, ""); code != 404 {
		t.Fatalf("bob fetched admin avatar image: got %d, want 404", code)
	}

	// Deleting admin's avatar clears /api/v1/me and removes files from disk, leaving bob's intact.
	if code, _, _ := call(h, "DELETE", "/api/v1/avatar", "", adminCookie, ""); code != 200 {
		t.Fatalf("DELETE /api/v1/avatar: got %d", code)
	}
	_, meCleared, _ := call(h, "GET", "/api/v1/me", "", adminCookie, "")
	var cleared map[string]any
	_ = json.Unmarshal([]byte(meCleared), &cleared)
	if cleared["avatar"] != "" {
		t.Fatalf("expected empty avatar after delete, got %v", cleared["avatar"])
	}
	adminDir := filepath.Join(dir, "images", id2[:2], id2)
	if _, err := os.Stat(adminDir); !os.IsNotExist(err) {
		t.Fatalf("expected deleted avatar dir %s to be gone, err=%v", adminDir, err)
	}
	if code, _, _ := call(h, "GET", "/img/"+bobID+"/128", "", bobCookie, ""); code != 200 {
		t.Fatalf("bob avatar affected by admin delete: %d", code)
	}
}
