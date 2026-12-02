package main

import (
    "net/http/httptest"
    "strings"
    "testing"
    "time"
)

func TestMusicAIWithoutCredentials(t *testing.T) {
    t.Setenv("GEMINI_API_KEY", "")
    w := httptest.NewRecorder()
    handleMusicQuery(w, httptest.NewRequest("POST", "/v1/music-query", strings.NewReader("{\"query\":\"Hindi songs\"}")))
    if w.Code != 503 { t.Fatalf("status %d", w.Code) }
}

func TestMusicAIRejectsBadInput(t *testing.T) {
    t.Setenv("GEMINI_API_KEY", "not-a-real-key")
    t.Setenv("GEMINI_MODEL", "test-model")
    for _, body := range []string{"{\"query\":\"\"}", "{\"query\":\"x\"} {}", "{\"query\":\"x\",\"unknown\":1}"} {
        w := httptest.NewRecorder()
        handleMusicQuery(w, httptest.NewRequest("POST", "/v1/music-query", strings.NewReader(body)))
        if w.Code != 400 { t.Fatalf("status %d", w.Code) }
    }
}

func TestMusicAIBudget(t *testing.T) {
    musicBudget.Lock()
    musicBudget.day, musicBudget.minute, musicBudget.daily, musicBudget.perMinute = 0, 0, 0, 0
    musicBudget.Unlock()
    now := time.Unix(1700000000, 0)
    if !reserveMusicAI(now, 3) || !reserveMusicAI(now, 3) || reserveMusicAI(now, 3) || !reserveMusicAI(now.Add(time.Minute), 3) || reserveMusicAI(now.Add(time.Minute), 3) {
        t.Fatal("quota not enforced")
    }
}

func TestMusicQueryCacheExpiry(t *testing.T) {
    now := time.Unix(1700000000,0)
    key := [32]byte{42}
    cacheMusicQuery(key,"Hindi songs",now)
    if v,ok := cachedMusicQuery(key,now.Add(time.Minute)); !ok || v != "Hindi songs" { t.Fatal("cache miss") }
    if _,ok := cachedMusicQuery(key,now.Add(11*time.Minute)); ok { t.Fatal("expired entry served") }
}
