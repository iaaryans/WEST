package webapi

import (
	"strings"
)

// Item extraction over generic InnerTube JSON. The walker-based approach is
// deliberately tolerant: album, playlist, search and related responses all
// embed musicResponsiveListItemRenderer / musicTwoRowItemRenderer nodes.

// songFromListItem builds a song object from a musicResponsiveListItemRenderer.
func songFromListItem(item map[string]interface{}) map[string]interface{} {
	if item == nil {
		return nil
	}
	videoID := ""
	title := ""
	var authors []interface{}
	albumName := ""
	albumID := ""
	durationText := ""

	// First flex column carries title + watch endpoint.
	flex := list(item, "flexColumns")
	if len(flex) > 0 {
		col := get(asMap(flex[0]), "musicResponsiveListItemFlexColumnRenderer")
		run := firstRun(get(col, "text"))
		if run != nil {
			title = asStr(run["text"])
			videoID = watchVideoID(asMap(run["navigationEndpoint"]))
		}
	}

	// Second flex column: author links, views, and possibly duration.
	if len(flex) > 1 {
		col := get(asMap(flex[1]), "musicResponsiveListItemFlexColumnRenderer")
		for _, r := range list(get(col, "text"), "runs") {
			rm := asMap(r)
			if rm == nil {
				continue
			}
			nav := asMap(rm["navigationEndpoint"])
			browse := get(nav, "browseEndpoint")
			if browse != nil {
				browseID := asStr(browse["browseId"])
				text := strings.TrimSpace(asStr(rm["text"]))
				if strings.HasPrefix(browseID, "UC") && text != "" && text != "•" {
					authors = append(authors, text)
				} else if strings.HasPrefix(browseID, "MPREb") {
					albumName = text
					albumID = browseID
				}
			} else if d := asStr(rm["text"]); durationRE.MatchString(strings.TrimSpace(d)) {
				durationText = strings.TrimSpace(d)
			}
		}
	}

	// Fixed column holds the duration for songs.
	if fixed := list(item, "fixedColumns"); len(fixed) > 0 {
		col := get(asMap(fixed[0]), "musicResponsiveListItemFixedColumnRenderer")
		if t := runsText(get(col, "text")); durationRE.MatchString(t) {
			durationText = t
		}
	}

	if videoID == "" {
		// Some rows carry the endpoint at the item level instead.
		videoID = watchVideoID(get(item, "navigationEndpoint"))
	}
	if videoID == "" {
		return nil
	}
	if authors == nil {
		authors = []interface{}{}
	}

	return map[string]interface{}{
		"kind":         "song",
		"videoId":      videoID,
		"title":        title,
		"authors":      authors,
		"albumName":    albumName,
		"albumId":      albumID,
		"durationText": durationText,
		"durationSec":  durationToSec(durationText),
		"thumbnail":    thumbnailFromItem(item),
	}
}

// watchVideoID pulls the videoId out of a watchEndpoint navigation target.
func watchVideoID(endpoint map[string]interface{}) string {
	if endpoint == nil {
		return ""
	}
	if we := get(endpoint, "watchEndpoint"); we != nil {
		return asStr(we["videoId"])
	}
	if we, ok := endpoint["watchEndpoint"].(map[string]interface{}); ok {
		return asStr(we["videoId"])
	}
	return asStr(endpoint["videoId"])
}

// twoRowItem classifies a musicTwoRowItemRenderer into album/artist/playlist/video.
func twoRowItem(item map[string]interface{}) map[string]interface{} {
	if item == nil {
		return nil
	}
	title := runsText(item["title"])
	nav := asMap(item["navigationEndpoint"])
	browse := get(nav, "browseEndpoint")
	videoID := watchVideoID(nav)

	thumb := thumbnailFromItem(item)

	if browse != nil {
		browseID := asStr(browse["browseId"])
		if browseID == "" {
			// twoRow navigation endpoints also live on title runs.
			if run := firstRun(item["title"]); run != nil {
				browse = get(asMap(run["navigationEndpoint"]), "browseEndpoint")
				if browse != nil {
					browseID = asStr(browse["browseId"])
				}
			}
		}
		if browseID == "" {
			return nil
		}
		subtitle := runsText(item["subtitle"])
		switch {
		case strings.HasPrefix(browseID, "MPREb"):
			return map[string]interface{}{
				"kind":      "album",
				"browseId":  browseID,
				"title":     title,
				"authors":   strings.Split(strings.Split(subtitle, " • ")[0], ", "),
				"year":      lastSubtitleToken(subtitle),
				"thumbnail": thumb,
			}
		case strings.HasPrefix(browseID, "UC"), strings.HasPrefix(browseID, "artist"):
			return map[string]interface{}{
				"kind":                 "artist",
				"browseId":             browseID,
				"title":                title,
				"subscribersCountText": subtitle,
				"thumbnail":            thumb,
			}
		default:
			return map[string]interface{}{
				"kind":          "playlist",
				"browseId":      browseID,
				"title":         title,
				"channel":       "",
				"songCountText": subtitle,
				"thumbnail":     thumb,
			}
		}
	}

	if videoID != "" {
		return map[string]interface{}{
			"kind":         "video",
			"videoId":      videoID,
			"title":        title,
			"authors":      strings.Split(strings.Split(runsText(item["subtitle"]), " • ")[0], ", "),
			"viewsText":    "",
			"durationText": "",
			"thumbnail":    thumb,
		}
	}
	return nil
}

func lastSubtitleToken(subtitle string) string {
	parts := strings.Split(subtitle, " • ")
	if len(parts) == 0 {
		return ""
	}
	return parts[len(parts)-1]
}

// browseItemFromListItem classifies a musicResponsiveListItemRenderer whose
// navigation is a browse endpoint (album / artist / playlist search rows).
func browseItemFromListItem(item map[string]interface{}) map[string]interface{} {
	if item == nil {
		return nil
	}
	title := ""
	browseID := ""

	flex := list(item, "flexColumns")
	if len(flex) > 0 {
		col := get(asMap(flex[0]), "musicResponsiveListItemFlexColumnRenderer")
		run := firstRun(get(col, "text"))
		if run != nil {
			title = asStr(run["text"])
			nav := asMap(run["navigationEndpoint"])
			browseID = asStr(get(nav, "browseEndpoint")["browseId"])
			if watchVideoID(nav) != "" {
				// Watch endpoints are handled by songFromListItem.
				return nil
			}
		}
	}
	if browseID == "" {
		// Album/artist/playlist rows carry the endpoint at item level.
		if nav := asMap(item["navigationEndpoint"]); nav != nil {
			browseID = asStr(get(nav, "browseEndpoint")["browseId"])
		}
	}
	if browseID == "" {
		return nil
	}

	// Second column: runs with artist links, year, counts, type labels.
	authors := []interface{}{}
	metaTail := ""
	if len(flex) > 1 {
		col := get(asMap(flex[1]), "musicResponsiveListItemFlexColumnRenderer")
		for _, r := range list(get(col, "text"), "runs") {
			rm := asMap(r)
			if rm == nil {
				continue
			}
			text := strings.TrimSpace(asStr(rm["text"]))
			if text == "" || text == " • " || text == "•" {
				continue
			}
			browse := get(asMap(rm["navigationEndpoint"]), "browseEndpoint")
			if browse != nil && strings.HasPrefix(asStr(browse["browseId"]), "UC") {
				authors = append(authors, text)
				continue
			}
			metaTail = text // last meaningful token: year, song count, type
		}
	}

	thumb := thumbnailFromItem(item)
	switch {
	case strings.HasPrefix(browseID, "MPREb"):
		return map[string]interface{}{
			"kind":      "album",
			"browseId":  browseID,
			"title":     title,
			"authors":   authors,
			"year":      metaTail,
			"thumbnail": thumb,
		}
	case strings.HasPrefix(browseID, "UC"), strings.HasPrefix(browseID, "artist"):
		return map[string]interface{}{
			"kind":                 "artist",
			"browseId":             browseID,
			"title":                title,
			"subscribersCountText": metaTail,
			"thumbnail":            thumb,
		}
	default:
		return map[string]interface{}{
			"kind":          "playlist",
			"browseId":      browseID,
			"title":         title,
			"channel":       authors,
			"songCountText": metaTail,
			"thumbnail":     thumb,
		}
	}
}

// walkBrowseItems collects non-watch list items under a node.
func walkBrowseItems(node interface{}) []map[string]interface{} {
	var out []map[string]interface{}
	walk(node, func(m map[string]interface{}) bool {
		if _, ok := m["musicResponsiveListItemRenderer"]; ok {
			if item := browseItemFromListItem(get(m, "musicResponsiveListItemRenderer")); item != nil {
				out = append(out, item)
			}
			return true // consumed
		}
		return false // keep descending
	})
	return out
}

// walkSongs collects every playable song (musicResponsiveListItemRenderer with a
// watch endpoint) under a node, in document order.
func walkSongs(node interface{}) []map[string]interface{} {
	var songs []map[string]interface{}
	walk(node, func(m map[string]interface{}) bool {
		if _, ok := m["musicResponsiveListItemRenderer"]; ok {
			if song := songFromListItem(get(m, "musicResponsiveListItemRenderer")); song != nil {
				songs = append(songs, song)
			}
			return true // consumed: do not descend into this item
		}
		return false // keep descending
	})
	return songs
}

// panelVideoSong builds a song from a playlistPanelVideoRenderer (the shape
// the `next` endpoint uses for the related queue).
func panelVideoSong(item map[string]interface{}) map[string]interface{} {
	if item == nil {
		return nil
	}
	videoID := asStr(item["videoId"])
	if videoID == "" {
		return nil
	}
	var authors []interface{}
	for _, key := range []string{"longBylineText", "shortBylineText"} {
		node := item[key]
		if node == nil {
			continue
		}
		for _, run := range asArr(asMap(node)["runs"]) {
			rm := asMap(run)
			if rm == nil {
				continue
			}
			browse := get(asMap(rm["navigationEndpoint"]), "browseEndpoint")
			if browse != nil {
				if id := asStr(browse["browseId"]); strings.HasPrefix(id, "UC") {
					if text := strings.TrimSpace(asStr(rm["text"])); text != "" && text != "•" {
						authors = append(authors, text)
					}
				}
			}
		}
		if len(authors) > 0 {
			break
		}
	}
	if authors == nil {
		authors = []interface{}{}
	}
	return map[string]interface{}{
		"kind":         "song",
		"videoId":      videoID,
		"title":        runsText(item["title"]),
		"authors":      authors,
		"durationText": runsText(item["lengthText"]),
		"durationSec":  durationToSec(strings.TrimSpace(runsText(item["lengthText"]))),
		"thumbnail":    bestThumbnail(get(item, "thumbnail")),
	}
}

// walkSongsAndPanels collects songs from both list items and panel videos —
// used by the related endpoint.
func walkSongsAndPanels(node interface{}) []map[string]interface{} {
	var songs []map[string]interface{}
	walk(node, func(m map[string]interface{}) bool {
		if _, ok := m["musicResponsiveListItemRenderer"]; ok {
			if song := songFromListItem(get(m, "musicResponsiveListItemRenderer")); song != nil {
				songs = append(songs, song)
			}
			return true // consumed
		}
		if _, ok := m["playlistPanelVideoRenderer"]; ok {
			if song := panelVideoSong(get(m, "playlistPanelVideoRenderer")); song != nil {
				songs = append(songs, song)
			}
			return true // consumed
		}
		return false // keep descending
	})
	return songs
}

// walkCards collects musicTwoRowItemRenderer-derived cards under a node.
func walkCards(node interface{}) []map[string]interface{} {
	var cards []map[string]interface{}
	walk(node, func(m map[string]interface{}) bool {
		if _, ok := m["musicTwoRowItemRenderer"]; ok {
			if card := twoRowItem(get(m, "musicTwoRowItemRenderer")); card != nil {
				cards = append(cards, card)
			}
			return true // consumed
		}
		return false // keep descending
	})
	return cards
}

// continuationOf finds a continuation token under a node (the usual
// "continuationCommand"/"token" shape in musicShelfRenderer continuations).
func continuationOf(node interface{}) string {
	var token string
	walk(node, func(m map[string]interface{}) bool {
		if token != "" {
			return true
		}
		if cmd := get(m, "continuationCommand"); cmd != nil {
			if t := asStr(cmd["token"]); t != "" {
				token = t
				return true
			}
		}
		if t := asStr(m["token"]); t != "" && strings.HasPrefix(t, "4qm") {
			token = t
			return true
		}
		return false
	})
	return token
}

// headerTitle digs the page title out of the assorted header renderers.
// Page headers (musicResponsiveHeaderRenderer / playlistHeaderRenderer) win
// over shelf headers ("Other versions" and friends) regardless of tree order.
func headerTitle(node interface{}) string {
	for _, key := range []string{"musicResponsiveHeaderRenderer", "playlistHeaderRenderer", "musicImmersiveHeaderRenderer"} {
		var title string
		walk(node, func(m map[string]interface{}) bool {
			if title != "" {
				return true
			}
			if _, ok := m[key]; ok {
				header := get(m, key)
				for _, titleKey := range []string{"title", "playlistTitle"} {
					if t := runsText(header[titleKey]); t != "" {
						title = t
						return true
					}
				}
			}
			return false
		})
		if title != "" {
			return title
		}
	}
	var title string
	walk(node, func(m map[string]interface{}) bool {
		if title != "" {
			return true
		}
		for _, key := range []string{"musicPlaylistShelfRenderer", "musicCarouselShelfBasicHeaderRenderer", "gridHeaderRenderer"} {
			if _, ok := m[key]; !ok {
				continue
			}
			header := get(m, key)
			for _, titleKey := range []string{"title", "playlistTitle"} {
				if t := runsText(header[titleKey]); t != "" {
					title = t
					return true
				}
			}
		}
		return false
	})
	return title
}
