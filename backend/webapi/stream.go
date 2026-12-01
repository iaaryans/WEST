package webapi

import (
	"fmt"
	"io"
	"net/http"
	"regexp"
	"strings"
	"time"
)

// videoIDRE matches the 11-character YouTube video id alphabet.
var videoIDRE = regexp.MustCompile(`^[A-Za-z0-9_-]{11}$`)

// httpClientStream has no overall timeout: audio bodies stream for minutes.
// Compression is disabled so Range semantics are not mangled by gzip.
var httpClientStream = &http.Client{
	Transport: &http.Transport{
		DisableCompression: true,
	},
}

// handleStream relays googlevideo audio to the browser with full Range
// support. The googlevideo URL is IP-bound to this server, so the browser
// could not fetch it directly even if CORS allowed it.
//
// A 403/429 from googlevideo usually means the URL expired or was
// rate-limited; the handler invalidates the cached resolution, re-resolves
// the video and retries once before surfacing the error.
func handleStream(w http.ResponseWriter, r *http.Request) {
	videoID := strings.TrimSpace(r.URL.Query().Get("videoId"))
	if !videoIDRE.MatchString(videoID) {
		jsonError(w, http.StatusBadRequest, "invalid_video_id", "videoId must be an 11-character YouTube video id.")
		return
	}

	// Audio bodies stream for minutes; the server's WriteTimeout would cut
	// them off. Clear the write deadline for this response only, like the
	// WebSocket handler clears its own after the upgrade.
	rc := http.NewResponseController(w)
	_ = rc.SetWriteDeadline(time.Time{})
	_ = rc.SetReadDeadline(time.Time{})

	res := resolvePlayer(videoID)
	if res.Status != "OK" || res.URL == "" {
		code := "unplayable"
		if res.Status == "LOGIN_REQUIRED" {
			code = "login_required"
		}
		jsonError(w, http.StatusServiceUnavailable, code,
			fmt.Sprintf("No playable audio stream for this track (%s).", res.Status))
		return
	}

	fetchUpstream := func(target string) *http.Response {
		req, err := http.NewRequest(http.MethodGet, target, nil)
		if err != nil {
			return nil
		}
		req = req.WithContext(r.Context())
		if rng := r.Header.Get("Range"); rng != "" {
			req.Header.Set("Range", rng)
		}
		req.Header.Set("User-Agent", defaultUserAgent)
		resp, err := httpClientStream.Do(req)
		if err != nil {
			return nil
		}
		return resp
	}

	resp := fetchUpstream(res.URL)
	if resp == nil || resp.StatusCode == http.StatusForbidden || resp.StatusCode == http.StatusTooManyRequests {
		if resp != nil {
			io.Copy(io.Discard, io.LimitReader(resp.Body, 1<<16))
			resp.Body.Close()
		}
		invalidatePlayer(videoID)
		res = resolvePlayer(videoID)
		if res.Status != "OK" || res.URL == "" {
			jsonError(w, http.StatusServiceUnavailable, "unplayable",
				"Audio stream expired and could not be re-resolved.")
			return
		}
		resp = fetchUpstream(res.URL)
	}
	if resp == nil {
		jsonError(w, http.StatusBadGateway, "upstream_error", "Audio server did not answer.")
		return
	}
	defer resp.Body.Close()

	// Relay the audio bytes and the headers the browser media stack needs.
	for _, h := range []string{"Content-Type", "Content-Length", "Content-Range", "Accept-Ranges"} {
		if v := resp.Header.Get(h); v != "" {
			w.Header().Set(h, v)
		}
	}
	if w.Header().Get("Content-Type") == "" {
		w.Header().Set("Content-Type", "application/octet-stream")
	}
	w.Header().Set("Cache-Control", "no-store")

	w.WriteHeader(resp.StatusCode)
	if r.Method == http.MethodHead {
		return
	}
	io.Copy(w, resp.Body)
}
