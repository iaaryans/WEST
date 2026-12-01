package webapi

import (
	"regexp"
	"strconv"
	"strings"
)

// durationRE matches InnerTube duration texts like "3:45" or "1:02:33".
var durationRE = regexp.MustCompile(`^\d{1,2}(:\d{2}){1,2}$`)

// yearRE matches a bare 4-digit year token in header subtitles.
var yearRE = regexp.MustCompile(`^\d{4}$`)

// durationToSec converts "h:mm:ss"/"mm:ss" into seconds (0 when unparseable).
func durationToSec(text string) int {
	if text == "" || !durationRE.MatchString(text) {
		return 0
	}
	parts := strings.Split(text, ":")
	seconds := 0
	for _, part := range parts {
		n, err := strconv.Atoi(part)
		if err != nil {
			return 0
		}
		seconds = seconds*60 + n
	}
	return seconds
}
