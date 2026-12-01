package webapi

import (
	"bytes"
	"encoding/json"
	"io"
	"net/http"
	"strings"
	"sync"
	"time"
)

// Player resolution with the Android app's client-fallback chain:
// VISIONOS (with visitorData) → VISIONOS retry with fresh visitorData →
// ANDROID_VR. Resolved URLs are cached with their real expiry so the stream
// proxy can re-resolve proactively instead of serving 403s.

type playerResolution struct {
	VideoID     string    `json:"videoId"`
	Status      string    `json:"status"`
	URL         string    `json:"url,omitempty"`
	MimeType    string    `json:"mimeType,omitempty"`
	Bitrate     int       `json:"bitrate,omitempty"`
	DurationSec int       `json:"durationSec,omitempty"`
	ExpiresAt   time.Time `json:"-"`
	Message     string    `json:"message,omitempty"`
}

type playerCacheEntry struct {
	resolution playerResolution
	stored     time.Time
}

var playerMu sync.Mutex
var playerCache = map[string]playerCacheEntry{}

func cacheGet(videoID string) (playerResolution, bool) {
	playerMu.Lock()
	defer playerMu.Unlock()
	entry, ok := playerCache[videoID]
	if !ok {
		return playerResolution{}, false
	}
	if time.Since(entry.stored) > playerCacheMaxAge {
		delete(playerCache, videoID)
		return playerResolution{}, false
	}
	if time.Now().After(entry.resolution.ExpiresAt.Add(-time.Minute)) {
		// Close to (or past) expiry: treat as stale so the caller re-resolves.
		return playerResolution{}, false
	}
	return entry.resolution, true
}

func cachePut(res playerResolution) {
	if res.VideoID == "" {
		return
	}
	playerMu.Lock()
	defer playerMu.Unlock()
	if len(playerCache) > 512 {
		// Prune the oldest tenth to bound memory.
		oldest := time.Now()
		var oldestKey string
		count := 0
		for k, v := range playerCache {
			if v.stored.Before(oldest) {
				oldest, oldestKey = v.stored, k
			}
			count++
			if count > 50 {
				break
			}
		}
		if oldestKey != "" {
			delete(playerCache, oldestKey)
		}
	}
	playerCache[res.VideoID] = playerCacheEntry{resolution: res, stored: time.Now()}
}

// invalidatePlayer drops a cached resolution (called when googlevideo 403s).
func invalidatePlayer(videoID string) {
	playerMu.Lock()
	defer playerMu.Unlock()
	delete(playerCache, videoID)
}

// resolvePlayer mirrors Innertube.player() from the Android innertube module.
func resolvePlayer(videoID string) playerResolution {
	if res, ok := cacheGet(videoID); ok {
		return res
	}

	// 1) VISIONOS client with cached visitorData.
	res := fetchPlayerClient(videoID, visitorData())
	if res.Status == "OK" && res.URL != "" {
		cachePut(res)
		return res
	}

	// LOGIN_REQUIRED (or a failure): refresh visitorData and retry once.
	if res.Status == "LOGIN_REQUIRED" || res.Status == "" {
		res = fetchPlayerClient(videoID, refreshVisitorData())
		if res.Status == "OK" && res.URL != "" {
			cachePut(res)
			return res
		}
	}

	// 2) ANDROID_VR fallback.
	vr := fetchPlayerVR(videoID)
	if vr.Status == "OK" && vr.URL != "" {
		cachePut(vr)
		return vr
	}

	if res.Status != "" {
		return res
	}
	return playerResolution{VideoID: videoID, Status: "UNPLAYABLE", Message: "No playable audio stream returned"}
}

// fetchPlayerClient performs the VISIONOS player request, like
// executePlayerRequest in Player.kt.
func fetchPlayerClient(videoID, visitor string) playerResolution {
	body := map[string]interface{}{
		"videoId": videoID,
		"playbackContext": map[string]interface{}{
			"contentPlaybackContext": map[string]interface{}{
				"html5Preference":    "HTML5_PREF_WANTS",
				"signatureTimestamp": 20717,
			},
		},
		"contentCheckOk": true,
		"racyCheckOk":    true,
		"context": map[string]interface{}{
			"client": map[string]interface{}{
				"clientName":    "VISIONOS",
				"clientVersion": "1.02",
				"deviceMake":    "Apple",
				"deviceModel":   "RealityDevice17,1",
				"userAgent":     visionOSUA,
				"osName":        "visionOS",
				"osVersion":     "26.5.23O471",
				"visitorData":   visitor,
				"hl":            "en",
				"gl":            "US",
			},
		},
	}
	headers := map[string]string{
		"X-YouTube-Client-Name":    "101",
		"X-YouTube-Client-Version": "1.02",
		"X-Goog-Visitor-Id":        visitor,
	}
	return decodePlayer(videoID, postPlayer(body, headers))
}

// fetchPlayerVR performs the ANDROID_VR fallback request.
func fetchPlayerVR(videoID string) playerResolution {
	body := map[string]interface{}{
		"videoId": videoID,
		"context": map[string]interface{}{
			"client": map[string]interface{}{
				"clientName":    "ANDROID_VR",
				"clientVersion": "1.60.19",
				"hl":            "en",
				"gl":            "US",
			},
		},
	}
	return decodePlayer(videoID, postPlayer(body, map[string]string{}))
}

func postPlayer(body map[string]interface{}, headers map[string]string) []byte {
	payload, err := json.Marshal(body)
	if err != nil {
		return nil
	}
	url := "https://www.youtube.com/youtubei/v1/player?prettyPrint=false"
	req, err := http.NewRequest(http.MethodPost, url, bytes.NewReader(payload))
	if err != nil {
		return nil
	}
	req.Header.Set("Content-Type", "application/json; charset=UTF-8")
	req.Header.Set("User-Agent", visionOSUA)
	req.Header.Set("Origin", "https://www.youtube.com")
	req.Header.Set("X-Goog-FieldMask", "playabilityStatus.status,playerConfig.audioConfig,streamingData.adaptiveFormats,videoDetails.videoId,videoDetails.lengthSeconds,streamingData.expiresInSeconds")
	for k, v := range headers {
		req.Header.Set(k, v)
	}
	resp, err := httpClient.Do(req)
	if err != nil {
		return nil
	}
	defer resp.Body.Close()
	if resp.StatusCode != http.StatusOK {
		io.Copy(io.Discard, io.LimitReader(resp.Body, 1<<16))
		return nil
	}
	data := make([]byte, 0, 64<<10)
	buf := make([]byte, 16<<10)
	for {
		n, readErr := resp.Body.Read(buf)
		data = append(data, buf[:n]...)
		if readErr != nil || len(data) > 4<<20 {
			break
		}
	}
	return data
}

// decodePlayer parses the player response and selects the best audio-only
// format (mirrors highestQualityFormat: audio-only, highest bitrate, prefer
// itag 140 m4a which plays everywhere through HTMLAudioElement).
func decodePlayer(videoID string, raw []byte) playerResolution {
	res := playerResolution{VideoID: videoID, Status: ""}
	if len(raw) == 0 {
		return res
	}
	var decoded map[string]interface{}
	if err := json.Unmarshal(raw, &decoded); err != nil {
		return res
	}

	playability := get(decoded, "playabilityStatus")
	if playability != nil {
		res.Status = asStr(playability["status"])
	}
	if res.Status == "" {
		res.Status = "UNPLAYABLE"
	}

	videoDetails := get(decoded, "videoDetails")
	if videoDetails != nil {
		res.DurationSec = flexInt(videoDetails["lengthSeconds"])
	}

	streaming := get(decoded, "streamingData")
	if streaming == nil {
		return res
	}

	bestURL := ""
	bestMime := ""
	bestScore := -1
	bestDur := 0

	formats := asArr(streaming["adaptiveFormats"])
	if len(formats) == 0 {
		formats = asArr(streaming["formats"])
	}
	for _, f := range formats {
		fm := asMap(f)
		if fm == nil {
			continue
		}
		if asStr(fm["connectionDirection"]) != "" {
			continue
		}
		mime := asStr(fm["mimeType"])
		if !strings.HasPrefix(mime, "audio/") {
			continue
		}
		url := asStr(fm["url"])
		if url == "" {
			// Signature-ciphered URLs need de-scrambling that the
			// audio-quality clients above are chosen precisely to avoid.
			continue
		}
		bitrate := flexInt(fm["bitrate"])
		itag := flexInt(fm["itag"])
		// m4a/AAC (140) plays in every browser including Safari; webm/opus
		// is higher quality on Chrome/Firefox but not Safari. Prefer AAC
		// first, then fall back to the best opus stream.
		score := bitrate
		if strings.HasPrefix(mime, "audio/mp4") {
			score += 1_000_000
		}
		if itag == 140 {
			score += 60_000 // slight bump within AAC between 128k variants
		}
		if score > bestScore {
			bestScore = score
			bestURL = url
			bestMime = mime
			bestDur = flexInt(fm["approxDurationMs"]) / 1000
		}
	}

	if bestURL == "" {
		res.Status = "UNPLAYABLE"
		res.Message = "No audio-only stream in the player response"
		return res
	}
	if bestDur > 0 {
		res.DurationSec = bestDur
	}
	res.Status = "OK"
	res.URL = bestURL
	res.MimeType = bestMime
	res.Bitrate = bestScore % 1_000_000
	if expires := flexInt(streaming["expiresInSeconds"]); expires > 0 {
		res.ExpiresAt = time.Now().Add(time.Duration(expires) * time.Second)
	} else {
		res.ExpiresAt = time.Now().Add(playerCacheTTL)
	}
	return res
}

// flexInt reads a JSON number-or-string as an int (InnerTube mixes both).
func flexInt(v interface{}) int {
	if f, ok := v.(float64); ok {
		return int(f)
	}
	if s, ok := v.(string); ok {
		return atoiSafe(s)
	}
	return 0
}

func intFrom(v interface{}) int {
	if f, ok := v.(float64); ok {
		return int(f)
	}
	return 0
}

func atoiSafe(s string) int {
	n := 0
	for _, c := range s {
		if c < '0' || c > '9' {
			return 0
		}
		n = n*10 + int(c-'0')
	}
	return n
}
