package party

import "testing"

func TestPrepareBarrierFreezesAndStartsAtCommonAnchor(t *testing.T) {
	p := NewPlaybackState()
	p.SetTrack(nil, &Track{VideoId: "abcdefghijk"}, 500, true, nil, nil)
	seq := p.Seq
	p.BeginPrepare()
	if !p.Preparing || p.IsPlaying || p.PositionAt(10000000000) != 500 { t.Fatal("preparation must freeze playhead") }
	p.ReadyMembers["guest"] = true
	if !p.FinishPrepare(1000, 750) || p.AnchorMs != 1750 || p.Seq != seq+1 || !p.IsPlaying || p.Preparing { t.Fatal("invalid coordinated start") }
	if p.FinishPrepare(2000, 750) { t.Fatal("stale readiness restarted playback") }
}

func TestNewControlCancelsPrepare(t *testing.T) {
	p := NewPlaybackState()
	p.SetTrack(nil, &Track{VideoId: "abcdefghijk"}, 0, true, nil, nil)
	p.BeginPrepare()
	p.Pause(nil, nil)
	if p.Preparing || p.FinishPrepare(1000, 750) || p.IsPlaying { t.Fatal("stale barrier restarted paused playback") }
}
