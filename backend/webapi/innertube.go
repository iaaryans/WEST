// Package webapi serves the WEST web player: an InnerTube proxy (search,
// browse, player resolution, lyrics) and a Range-aware audio stream relay.
//
// Browsers cannot talk to YouTube Music directly — CORS forbids the InnerTube
// API and googlevideo stream URLs are bound to the requesting client's IP —
// so every catalog call goes through this backend, mirroring the request
// logic of the Android app's `innertube` module.
package webapi

import (
	"bytes"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net/http"
	"strings"
	"sync"
	"time"
)

const (
	innerTubeHost     = "https://music.youtube.com"
	innerTubeAPIKey   = "AIzaSyAO_FJ2SlqU8Q4STEHLGCilw_Y9_11qcW8"
	defaultUserAgent  = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
	visionOSUA        = "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15"
	requestTimeout    = 10 * time.Second
	playerEndpoint    = "/youtubei/v1/player"
	browseEndpoint    = "/youtubei/v1/browse"
	searchEndpoint    = "/youtubei/v1/search"
	suggestEndpoint   = "/youtubei/v1/music/get_search_suggestions"
	nextEndpoint      = "/youtubei/v1/next"
	lyricsEndpoint    = "/youtubei/v1/get_song_lyrics" //nolint:revive // path is descriptive
	playerCacheTTL    = 25 * time.Minute
	playerCachePrune  = 5 * time.Minute
	playerCacheMaxAge = 2 * time.Hour
)

// search filter params mirrored from Innertube.kt SearchFilter.
var searchFilters = map[string]string{
	"song":               "EgWKAQIIAWoKEAkQBRAKEAMQBA%3D%3D",
	"video":              "EgWKAQIQAWoKEAkQChAFEAMQBA%3D%3D",
	"album":              "EgWKAQIYAWoKEAkQChAFEAMQBA%3D%3D",
	"artist":             "EgWKAQIgAWoKEAkQChAFEAMQBA%3D%3D",
	"community_playlist": "EgeKAQQoAEABagoQAxAEEAoQCRAF",
	"featured_playlist":  "EgeKAQQoADgBagwQDhAKEAMQBRAJEAQ%3D",
}

var httpClient = &http.Client{Timeout: requestTimeout}

var visitorMu sync.Mutex
var cachedVisitorData = "Cgt4VUtYTFhDclJQZyjMjevVBjIKCgJJThIEGgAg"

func visitorData() string {
	visitorMu.Lock()
	defer visitorMu.Unlock()
	return cachedVisitorData
}

func refreshVisitorData() string {
	visitorMu.Lock()
	defer visitorMu.Unlock()
	req, err := http.NewRequest(http.MethodGet, "https://www.youtube.com", nil)
	if err != nil {
		return cachedVisitorData
	}
	req.Header.Set("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
	resp, err := httpClient.Do(req)
	if err != nil {
		return cachedVisitorData
	}
	defer resp.Body.Close()
	body, err := io.ReadAll(io.LimitReader(resp.Body, 2<<20))
	if err != nil {
		return cachedVisitorData
	}
	if match := extractJSONString(body, "visitorData"); match != "" {
		cachedVisitorData = match
	}
	return cachedVisitorData
}

// innerTube POSTs an InnerTube request with the WEB (music) client context
// and decodes the response into a generic map.
func innerTube(endpoint string, body map[string]interface{}, extraHeaders map[string]string) (map[string]interface{}, error) {
	if body == nil {
		body = map[string]interface{}{}
	}
	if _, ok := body["context"]; !ok {
		body["context"] = webContext()
	}
	payload, err := json.Marshal(body)
	if err != nil {
		return nil, err
	}
	url := fmt.Sprintf("%s%s?key=%s&prettyPrint=false", innerTubeHost, endpoint, innerTubeAPIKey)
	req, err := http.NewRequest(http.MethodPost, url, bytes.NewReader(payload))
	if err != nil {
		return nil, err
	}
	req.Header.Set("Content-Type", "application/json; charset=UTF-8")
	req.Header.Set("User-Agent", defaultUserAgent)
	req.Header.Set("Origin", "https://music.youtube.com")
	req.Header.Set("X-Goog-Api-Key", innerTubeAPIKey)
	for k, v := range extraHeaders {
		req.Header.Set(k, v)
	}
	resp, err := httpClient.Do(req)
	if err != nil {
		return nil, err
	}
	defer resp.Body.Close()
	if resp.StatusCode != http.StatusOK {
		io.Copy(io.Discard, io.LimitReader(resp.Body, 1<<16))
		return nil, fmt.Errorf("innertube %s: status %d", endpoint, resp.StatusCode)
	}
	var decoded map[string]interface{}
	if err := json.NewDecoder(resp.Body).Decode(&decoded); err != nil {
		return nil, err
	}
	return decoded, nil
}

func webContext() map[string]interface{} {
	return map[string]interface{}{
		"client": map[string]interface{}{
			"clientName":    "WEB_REMIX",
			"clientVersion": "1.20250101.01.00",
			"hl":            "en",
			"gl":            "US",
			"visitorData":   visitorData(),
		},
	}
}

// ---- JSON walking helpers (defensive: YouTube Music shapes shift) ----

func asMap(v interface{}) map[string]interface{} {
	m, _ := v.(map[string]interface{})
	return m
}

func asArr(v interface{}) []interface{} {
	a, _ := v.([]interface{})
	return a
}

func asStr(v interface{}) string {
	s, _ := v.(string)
	return s
}

// get returns asMap(m)[key] if both exist — accepts any JSON node.
func get(m interface{}, key string) map[string]interface{} {
	mm := asMap(m)
	if mm == nil {
		return nil
	}
	return asMap(mm[key])
}

// list returns m[key] if present and an array.
func list(m map[string]interface{}, key string) []interface{} {
	if m == nil {
		return nil
	}
	return asArr(m[key])
}

// runsText joins the "runs" texts of a text node {"runs":[{"text": "..."}]}.
func runsText(node interface{}) string {
	m := asMap(node)
	if m == nil {
		return ""
	}
	var sb strings.Builder
	for _, r := range asArr(m["runs"]) {
		sb.WriteString(asStr(asMap(r)["text"]))
	}
	return sb.String()
}

// firstRun returns the first run map of a runs text node.
func firstRun(node interface{}) map[string]interface{} {
	m := asMap(node)
	if m == nil {
		return nil
	}
	for _, r := range asArr(m["runs"]) {
		if rm := asMap(r); rm != nil {
			return rm
		}
	}
	return nil
}

// extractJSONString scans a raw body for "key":"value" without a full decode.
func extractJSONString(body []byte, key string) string {
	needle := "\"" + key + "\":\""
	idx := bytes.Index(body, []byte(needle))
	if idx < 0 {
		return ""
	}
	rest := body[idx+len(needle):]
	end := bytes.IndexByte(rest, '"')
	if end < 0 || end > 512 {
		return ""
	}
	return string(rest[:end])
}

var errNotFound = errors.New("not found")

// walk traverses the decoded InnerTube JSON and calls visit for every map node.
// visit returning true stops descending into that node's children.
func walk(node interface{}, visit func(m map[string]interface{}) bool) {
	switch v := node.(type) {
	case map[string]interface{}:
		if stop := visit(v); stop {
			return
		}
		for _, child := range v {
			walk(child, visit)
		}
	case []interface{}:
		for _, child := range v {
			walk(child, visit)
		}
	}
}

// bestThumbnail picks the largest thumbnail URL from a musicThumbnailRenderer-
// shaped node, tolerating missing pieces.
func bestThumbnail(node map[string]interface{}) string {
	if node == nil {
		return ""
	}
	tr := get(get(node, "thumbnail"), "musicThumbnailRenderer")
	var sources []interface{}
	if tr != nil {
		sources = list(get(tr, "thumbnail"), "thumbnails")
	}
	if sources == nil {
		sources = list(node, "thumbnails")
	}
	url := ""
	size := -1
	for _, t := range sources {
		tm := asMap(t)
		if tm == nil {
			continue
		}
		u := asStr(tm["url"])
		w := 0
		if f, ok := tm["width"].(float64); ok {
			w = int(f)
		}
		if u != "" && w >= size {
			url, size = u, w
		}
	}
	if url == "" && len(node) > 0 {
		// Last resort: dig recursively for any "url" under this node.
		walk(node, func(m map[string]interface{}) bool {
			if u := asStr(m["url"]); strings.Contains(u, "http") && url == "" {
				url = u
				return true
			}
			return false
		})
	}
	return url
}

// thumbnailFromItem extracts artwork from any renderer's thumbnail field.
func thumbnailFromItem(item map[string]interface{}) string {
	if t := bestThumbnail(item); t != "" {
		return t
	}
	if tr := get(item, "thumbnail"); tr != nil {
		if t := bestThumbnail(tr); t != "" {
			return t
		}
	}
	return ""
}
