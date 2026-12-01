package webapi

import (
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"testing"
)

func TestCatalogEmptyArrays(t *testing.T) {
	out := catalogItems(map[string]interface{}{})
	for _, key := range []string{"songs", "videos", "albums", "artists", "playlists"} {
		if out[key] == nil { t.Fatalf("%s must serialize as an array", key) }
	}
}
func TestCatalogContinuation(t *testing.T) {
	root := map[string]interface{}{"nextContinuationData": map[string]interface{}{"continuation": "next-page"}}
	if got := catalogContinuation(root); got != "next-page" { t.Fatalf("got %q", got) }
}
func TestCatalogMoodCategories(t *testing.T) {
	var root map[string]interface{}
	if err := json.Unmarshal([]byte(`{"musicNavigationButtonRenderer":{"buttonText":{"runs":[{"text":"Happy"}]},"clickCommand":{"browseEndpoint":{"browseId":"FEmusic_moods","params":"abc"}}}}`), &root); err != nil { t.Fatal(err) }
	got := moodCategories(root)
	if len(got) != 1 || got[0]["title"] != "Happy" || got[0]["params"] != "abc" { t.Fatalf("unexpected categories: %v", got) }
}
func TestCatalogRouteValidation(t *testing.T) {
	mux := http.NewServeMux()
	RegisterRoutes(mux)
	for _, path := range []string{"/api/ytm/search", "/api/ytm/search-more", "/api/ytm/suggestions", "/api/ytm/browse", "/api/ytm/related", "/api/ytm/mood-shelves", "/api/ytm/lyrics"} {
		w := httptest.NewRecorder()
		mux.ServeHTTP(w, httptest.NewRequest("GET", path, nil))
		if w.Code != http.StatusBadRequest { t.Errorf("%s: got %d", path, w.Code) }
	}
}
