package webapi

import (
	"net/http"
	"strings"
)

// Reuse the existing catalog parsers and keep response arrays non-null for the web client.
func catalogItems(root interface{}) map[string][]map[string]interface{} {
	out := map[string][]map[string]interface{}{
		"songs": {}, "videos": {}, "albums": {}, "artists": {}, "playlists": {},
	}
	seen := map[string]bool{}
	add := func(item map[string]interface{}) {
		if item == nil { return }
		kind := asStr(item["kind"])
		key := kind + "s"
		if _, ok := out[key]; !ok { return }
		id := asStr(item["videoId"])
		if id == "" { id = asStr(item["browseId"]) }
		if id == "" || seen[kind+":"+id] { return }
		seen[kind+":"+id] = true
		// Playlist channels are strings in the web contract.
		if kind == "playlist" {
			if authors, ok := item["channel"].([]interface{}); ok {
				names := []string{}
				for _, author := range authors { if name := asStr(author); name != "" { names = append(names, name) } }
				item["channel"] = strings.Join(names, ", ")
			}
		}
		out[key] = append(out[key], item)
	}
	walk(root, func(m map[string]interface{}) bool {
		if item := get(m, "musicResponsiveListItemRenderer"); item != nil {
			if song := songFromListItem(item); song != nil { add(song) } else { add(browseItemFromListItem(item)) }
			return true
		}
		if item := get(m, "musicTwoRowItemRenderer"); item != nil { add(twoRowItem(item)); return true }
		if item := get(m, "playlistPanelVideoRenderer"); item != nil { add(panelVideoSong(item)); return true }
		return false
	})
	return out
}

func catalogContinuation(root interface{}) string {
	var token string
	walk(root, func(m map[string]interface{}) bool {
		if token != "" { return true }
		for _, key := range []string{"nextContinuationData", "reloadContinuationData"} {
			if next := get(m, key); next != nil {
				if s := asStr(next["continuation"]); s != "" { token = s; return true }
			}
		}
		return false
	})
	if token == "" { token = continuationOf(root) }
	return token
}

func search(query string) (map[string]interface{}, error) {
	return searchCatalog(map[string]interface{}{"query": query})
}

func searchContinuation(query, continuation string) (map[string]interface{}, error) {
	return searchCatalog(map[string]interface{}{"continuation": continuation})
}

func searchCatalog(body map[string]interface{}) (map[string]interface{}, error) {
	root, err := innerTube(searchEndpoint, body, nil)
	if err != nil { return nil, err }
	result := map[string]interface{}{}
	for key, items := range catalogItems(root) { result[key] = items }
	if token := catalogContinuation(root); token != "" { result["continuation"] = token }
	return result, nil
}

func searchSuggestions(query string) ([]string, error) {
	root, err := innerTube(suggestEndpoint, map[string]interface{}{"input": query}, nil)
	if err != nil { return nil, err }
	out := []string{}
	seen := map[string]bool{}
	walk(root, func(m map[string]interface{}) bool {
		if suggestion := get(m, "searchSuggestionRenderer"); suggestion != nil {
			q := asStr(get(get(suggestion, "navigationEndpoint"), "searchEndpoint")["query"])
			if q != "" && !seen[q] { out = append(out, q); seen[q] = true }
			return true
		}
		return false
	})
	return out, nil
}

func browseCatalog(id, params, continuation string) (map[string]interface{}, error) {
	body := map[string]interface{}{"browseId": id}
	if params != "" { body["params"] = params }
	if continuation != "" { body = map[string]interface{}{"continuation": continuation} }
	return innerTube(browseEndpoint, body, nil)
}

func catalogHeader(root interface{}) map[string]interface{} {
	for _, key := range []string{"musicResponsiveHeaderRenderer", "musicDetailHeaderRenderer", "playlistHeaderRenderer", "musicImmersiveHeaderRenderer", "musicVisualHeaderRenderer"} {
		var header map[string]interface{}
		walk(root, func(m map[string]interface{}) bool {
			if header != nil { return true }
			if h := get(m, key); h != nil { header = h; return true }
			return false
		})
		if header != nil { return header }
	}
	return nil
}

func browsePage(id, params, continuation string) (map[string]interface{}, error) {
	root, err := browseCatalog(id, params, continuation)
	if err != nil { return nil, err }
	items := catalogItems(root)
	header := catalogHeader(root)
	title := runsText(header["title"])
	if title == "" { title = headerTitle(root) }
	thumbnail := thumbnailFromItem(header)
	authors := []string{}
	for _, key := range []string{"subtitle", "straplineTextOne", "secondSubtitle"} {
		for _, run := range list(get(header, key), "runs") {
			r := asMap(run)
			id := asStr(get(get(r, "navigationEndpoint"), "browseEndpoint")["browseId"])
			if strings.HasPrefix(id, "UC") {
				if name := asStr(r["text"]); name != "" { authors = append(authors, name) }
			}
		}
	}
	token := catalogContinuation(root)
	if strings.HasPrefix(id, "UC") || strings.HasPrefix(id, "artist") {
		return map[string]interface{}{"kind": "artist", "artist": map[string]interface{}{
			"name": title, "thumbnail": thumbnail, "description": runsText(header["description"]),
			"songs": items["songs"], "songsContinuation": token, "albums": items["albums"], "singles": []map[string]interface{}{},
		}}, nil
	}
	kind := "playlist"
	if strings.HasPrefix(id, "MPREb") { kind = "album" }
	return map[string]interface{}{"kind": kind, kind: map[string]interface{}{
		"title": title, "authors": authors, "thumbnail": thumbnail, "songs": items["songs"], "songsContinuation": token,
	}}, nil
}

func videoParam(w http.ResponseWriter, r *http.Request) (string, bool) {
	id := strings.TrimSpace(r.URL.Query().Get("videoId"))
	if !videoIDRE.MatchString(id) {
		jsonError(w, http.StatusBadRequest, "invalid_video_id", "videoId must be an 11-character id.")
		return "", false
	}
	return id, true
}

func nextBrowseID(root interface{}, title, prefix string) string {
	var id string
	walk(root, func(m map[string]interface{}) bool {
		if id != "" { return true }
		tab := get(m, "tabRenderer")
		if tab == nil { return false }
		browse := get(get(tab, "endpoint"), "browseEndpoint")
		candidate := asStr(browse["browseId"])
		if candidate != "" && (strings.EqualFold(asStr(tab["title"]), title) || strings.HasPrefix(candidate, prefix)) { id = candidate }
		return false
	})
	return id
}

func handleRelated(w http.ResponseWriter, r *http.Request) {
	id, ok := videoParam(w, r); if !ok { return }
	root, err := innerTube(nextEndpoint, map[string]interface{}{"videoId": id}, nil)
	if err != nil { jsonError(w, http.StatusBadGateway, "related_failed", "Related tracks failed upstream."); return }
	if related := nextBrowseID(root, "Related", "MPTR"); related != "" {
		if page, failure := browseCatalog(related, "", ""); failure == nil { root = page }
	}
	items := catalogItems(root)
	songs := []map[string]interface{}{}
	for _, song := range items["songs"] { if asStr(song["videoId"]) != id { songs = append(songs, song) } }
	jsonResponse(w, http.StatusOK, map[string]interface{}{"songs": songs, "albums": items["albums"], "artists": items["artists"]})
}

func moodCategories(root interface{}) []map[string]interface{} {
	out := []map[string]interface{}{}
	seen := map[string]bool{}
	walk(root, func(m map[string]interface{}) bool {
		button := get(m, "musicNavigationButtonRenderer")
		if button == nil { return false }
		endpoint := get(get(button, "clickCommand"), "browseEndpoint")
		if endpoint == nil { endpoint = get(get(button, "navigationEndpoint"), "browseEndpoint") }
		id, params := asStr(endpoint["browseId"]), asStr(endpoint["params"])
		title := runsText(button["buttonText"])
		key := id + ":" + params
		if id != "" && title != "" && !seen[key] {
			seen[key] = true
			item := map[string]interface{}{"title": title, "browseId": id, "params": params}
			if color, ok := get(button, "solid")["leftStripeColor"].(float64); ok { item["stripeColor"] = color }
			out = append(out, item)
		}
		return true
	})
	return out
}

func handleMoods(w http.ResponseWriter, r *http.Request) {
	root, err := browseCatalog("FEmusic_moods_and_genres", "", "")
	if err != nil { jsonError(w, http.StatusBadGateway, "moods_failed", "Mood categories failed upstream."); return }
	jsonResponse(w, http.StatusOK, moodCategories(root))
}

func moodShelves(root interface{}) []map[string]interface{} {
	out := []map[string]interface{}{}
	walk(root, func(m map[string]interface{}) bool {
		for _, key := range []string{"musicCarouselShelfRenderer", "musicImmersiveCarouselShelfRenderer", "gridRenderer"} {
			shelf := get(m, key)
			if shelf == nil { continue }
			title := runsText(get(get(shelf, "header"), "musicCarouselShelfBasicHeaderRenderer")["title"])
			if title == "" { title = runsText(get(get(shelf, "header"), "gridHeaderRenderer")["title"]) }
			if title == "" { title = "Playlists" }
			playlists := []map[string]interface{}{}
			for _, item := range catalogItems(shelf)["playlists"] {
				playlists = append(playlists, map[string]interface{}{"title": item["title"], "browseId": item["browseId"], "imageUrl": item["thumbnail"]})
			}
			if len(playlists) > 0 { out = append(out, map[string]interface{}{"title": title, "playlists": playlists}) }
			return true
		}
		return false
	})
	return out
}

func handleMoodShelves(w http.ResponseWriter, r *http.Request) {
	id := strings.TrimSpace(r.URL.Query().Get("browseId"))
	if id == "" { jsonError(w, http.StatusBadRequest, "missing_browse_id", "browseId is required."); return }
	root, err := browseCatalog(id, r.URL.Query().Get("params"), "")
	if err != nil { jsonError(w, http.StatusBadGateway, "moods_failed", "Mood playlists failed upstream."); return }
	jsonResponse(w, http.StatusOK, moodShelves(root))
}

func handleLyrics(w http.ResponseWriter, r *http.Request) {
	id, ok := videoParam(w, r); if !ok { return }
	root, err := innerTube(nextEndpoint, map[string]interface{}{"videoId": id}, nil)
	if err != nil { jsonError(w, http.StatusBadGateway, "lyrics_failed", "Lyrics lookup failed upstream."); return }
	result := map[string]interface{}{"source": "none"}
	if browseID := nextBrowseID(root, "Lyrics", "MPLY"); browseID != "" {
		page, failure := browseCatalog(browseID, "", "")
		if failure != nil { jsonError(w, http.StatusBadGateway, "lyrics_failed", "Lyrics failed upstream."); return }
		var lyrics string
		walk(page, func(m map[string]interface{}) bool {
			if lyrics != "" { return true }
			if shelf := get(m, "musicDescriptionShelfRenderer"); shelf != nil { lyrics = runsText(shelf["description"]); return true }
			return false
		})
		if lyrics != "" { result["source"] = "innertube"; result["text"] = lyrics }
	}
	jsonResponse(w, http.StatusOK, result)
}
