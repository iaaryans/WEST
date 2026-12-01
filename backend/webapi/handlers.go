package webapi

import (
	"encoding/json"
	"net/http"
	"strings"
)

// RegisterRoutes mounts the web player API on the existing party backend mux.
// Routes live under /api/ytm/ so they cannot collide with /api/parties/*.
//
// CORS and OPTIONS are already handled globally by the backend's
// corsMiddleware (JAM_ALLOWED_ORIGINS); nothing is repeated here.
func RegisterRoutes(mux *http.ServeMux) {
	mux.HandleFunc("GET /api/ytm/search", handleSearch)
	mux.HandleFunc("GET /api/ytm/search-more", handleSearchMore)
	mux.HandleFunc("GET /api/ytm/suggestions", handleSuggestions)
	mux.HandleFunc("GET /api/ytm/browse", handleBrowse)
	mux.HandleFunc("GET /api/ytm/player", handlePlayerInfo)
	mux.HandleFunc("GET /api/ytm/stream", handleStream)
	mux.HandleFunc("GET /api/ytm/related", handleRelated)
	mux.HandleFunc("GET /api/ytm/moods", handleMoods)
	mux.HandleFunc("GET /api/ytm/mood-shelves", handleMoodShelves)
	mux.HandleFunc("GET /api/ytm/lyrics", handleLyrics)
}

// ---- GET /api/ytm/search?q=... ----

func handleSearch(w http.ResponseWriter, r *http.Request) {
	query := strings.TrimSpace(r.URL.Query().Get("q"))
	if query == "" {
		jsonError(w, http.StatusBadRequest, "missing_query", "q is required.")
		return
	}
	var results map[string]interface{}
	var err error
	if continuation := strings.TrimSpace(r.URL.Query().Get("continuation")); continuation != "" {
		results, err = searchContinuation(query, continuation)
	} else {
		results, err = search(query)
	}
	if err != nil {
		jsonError(w, http.StatusBadGateway, "search_failed", "Search failed upstream.")
		return
	}
	jsonResponse(w, http.StatusOK, results)
}

// ---- GET /api/ytm/search-more?q=...&continuation=... ----

func handleSearchMore(w http.ResponseWriter, r *http.Request) {
	query := strings.TrimSpace(r.URL.Query().Get("q"))
	continuation := strings.TrimSpace(r.URL.Query().Get("continuation"))
	if query == "" || continuation == "" {
		jsonError(w, http.StatusBadRequest, "missing_params", "q and continuation are required.")
		return
	}
	results, err := searchContinuation(query, continuation)
	if err != nil {
		jsonError(w, http.StatusBadGateway, "search_failed", "Search continuation failed upstream.")
		return
	}
	jsonResponse(w, http.StatusOK, results)
}

// ---- GET /api/ytm/suggestions?q=... ----

func handleSuggestions(w http.ResponseWriter, r *http.Request) {
	query := strings.TrimSpace(r.URL.Query().Get("q"))
	if query == "" {
		jsonError(w, http.StatusBadRequest, "missing_query", "q is required.")
		return
	}
	suggestions, err := searchSuggestions(query)
	if err != nil {
		// Suggestions are best-effort: degrade to an empty list, not an error.
		jsonResponse(w, http.StatusOK, []string{})
		return
	}
	jsonResponse(w, http.StatusOK, suggestions)
}

// ---- GET /api/ytm/browse?browseId=...&params=...&continuation=... ----

func handleBrowse(w http.ResponseWriter, r *http.Request) {
	browseID := strings.TrimSpace(r.URL.Query().Get("browseId"))
	if browseID == "" {
		jsonError(w, http.StatusBadRequest, "missing_browse_id", "browseId is required.")
		return
	}
	params := r.URL.Query().Get("params")
	continuation := r.URL.Query().Get("continuation")
	page, err := browsePage(browseID, params, continuation)
	if err != nil {
		jsonError(w, http.StatusBadGateway, "browse_failed", "Browse failed upstream.")
		return
	}
	jsonResponse(w, http.StatusOK, page)
}

// ---- GET /api/ytm/player?videoId=... ----

func handlePlayerInfo(w http.ResponseWriter, r *http.Request) {
	videoID := strings.TrimSpace(r.URL.Query().Get("videoId"))
	if !videoIDRE.MatchString(videoID) {
		jsonError(w, http.StatusBadRequest, "invalid_video_id", "videoId must be an 11-character id.")
		return
	}
	res := resolvePlayer(videoID)
	status := http.StatusOK
	if res.Status != "OK" {
		status = http.StatusServiceUnavailable
	}
	// The googlevideo URL itself never reaches the browser: the proxy URL
	// is the only address the web player needs.
	out := map[string]interface{}{
		"videoId":     res.VideoID,
		"status":      res.Status,
		"durationSec": res.DurationSec,
		"mimeType":    res.MimeType,
		"bitrate":     res.Bitrate,
	}
	if res.Message != "" {
		out["message"] = res.Message
	}
	jsonResponse(w, status, out)
}

// ---- shared helpers ----

func jsonResponse(w http.ResponseWriter, status int, data interface{}) {
	w.Header().Set("Content-Type", "application/json")
	w.WriteHeader(status)
	writeJSON(w, data)
}

func writeJSON(w http.ResponseWriter, data interface{}) {
	enc := json.NewEncoder(w)
	_ = enc.Encode(data)
}

func jsonError(w http.ResponseWriter, status int, code, message string) {
	jsonResponse(w, status, map[string]string{
		"error":   code,
		"message": message,
	})
}
