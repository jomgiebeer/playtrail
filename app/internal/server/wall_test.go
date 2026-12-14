package server

import (
	"encoding/json"
	"os"
	"path/filepath"
	"strconv"
	"strings"
	"testing"
)

// addCover gives an album with a picture file to this server's library.
func addCover(t *testing.T, s *Server, id string) {
	t.Helper()
	dir := filepath.Join(s.Cfg.DataDir, "images", id[:2], id)
	if err := os.MkdirAll(dir, 0o755); err != nil {
		t.Fatal(err)
	}
	if err := os.WriteFile(filepath.Join(dir, "300x300.jpg"), []byte("pic-"+id), 0o644); err != nil {
		t.Fatal(err)
	}
	if _, err := s.St.DB.Exec(`INSERT INTO albums(title,image) VALUES(?,?)`, "Secret title "+id, id); err != nil {
		t.Fatal(err)
	}
}

func TestLoginWallMixesEveryonesCoversAndShowsNothingElse(t *testing.T) {
	h := newHub(t, t.TempDir())
	defer func() { h.Close() }()
	_, _, admin := call(h, "POST", "/api/v1/login", `{"password":"main-password"}`, "", "")
	if c, _, _ := call(h, "POST", "/api/v1/users", `{"name":"anna","password":"anna-secret-1"}`, admin, ""); c != 200 {
		t.Fatalf("add user: %d", c)
	}
	addCover(t, h.main.srv, "mainalbum01")
	addCover(t, h.byName("anna"), "annaalbum01")

	code, body, _ := call(h, "GET", "/api/v1/wall", "", "", "") // nobody logged in
	var got struct{ N int }
	if code != 200 || json.Unmarshal([]byte(body), &got) != nil || got.N != 2 {
		t.Fatalf("wall: %d %s", code, body)
	}
	seen := map[string]bool{}
	for i := range got.N {
		code, pic, _ := call(h, "GET", "/api/v1/wall/"+strconv.Itoa(i), "", "", "")
		if code != 200 {
			t.Fatalf("picture %d: %d", i, code)
		}
		seen[pic] = true
	}
	if !seen["pic-mainalbum01"] || !seen["pic-annaalbum01"] {
		t.Fatalf("not everyone's covers: %v", seen)
	}
	if strings.Contains(body, "Secret") || strings.Contains(body, "album01") {
		t.Fatalf("the wall tells more than pictures: %s", body)
	}
	for _, bad := range []string{"2", "-1", "x", "..%2F..%2Fplaytrail.db"} {
		if code, _, _ := call(h, "GET", "/api/v1/wall/"+bad, "", "", ""); code != 404 {
			t.Fatalf("wall/%s: %d", bad, code)
		}
	}
}

func TestMixWallTakesTurns(t *testing.T) {
	got := mixWall([][]string{{"a1", "a2", "a3", "a4"}, {"b1"}}, 3)
	has := map[string]bool{}
	for _, g := range got {
		has[g] = true
	}
	if len(got) != 3 || !has["b1"] || !has["a1"] || !has["a2"] {
		t.Fatalf("got %v", got)
	}
}
