package main

import (
	"bytes"
	"encoding/json"
	"errors"
	"fmt"
	"log"
	"net/http"
	"os"
	"path/filepath"
	"strings"
	"sync"
	"time"
)

type state struct {
	LastReset time.Time `json:"last_reset"`
	Sent      bool      `json:"sent"`
}
type config struct {
	Interval                                             time.Duration
	Token, Webhook, Message, MediaURL, StateFile, Listen string
}

var mu sync.Mutex

func main() {
	c := config{Interval: 30 * 24 * time.Hour, Token: os.Getenv("DMS_RESET_TOKEN"), Webhook: os.Getenv("DMS_DISCORD_WEBHOOK"), Message: os.Getenv("DMS_MESSAGE"), MediaURL: os.Getenv("DMS_MEDIA_URL"), StateFile: env("DMS_STATE_FILE", "/var/lib/deadman-switch/state.json"), Listen: env("DMS_LISTEN", "127.0.0.1:8787")}
	if d := os.Getenv("DMS_INTERVAL"); d != "" {
		var err error
		c.Interval, err = time.ParseDuration(d)
		if err != nil || c.Interval <= 0 {
			log.Fatal("DMS_INTERVAL must be a positive Go duration, e.g. 720h")
		}
	}
	if c.Token == "" {
		log.Fatal("DMS_RESET_TOKEN is required")
	}
	if c.Webhook == "" || c.Message == "" {
		log.Fatal("DMS_DISCORD_WEBHOOK and DMS_MESSAGE are required")
	}
	if err := os.MkdirAll(filepath.Dir(c.StateFile), 0700); err != nil {
		log.Fatal(err)
	}
	if _, err := os.Stat(c.StateFile); errors.Is(err, os.ErrNotExist) {
		if err = save(c.StateFile, state{LastReset: time.Now().UTC()}); err != nil {
			log.Fatal(err)
		}
	}
	http.HandleFunc("POST /reset", func(w http.ResponseWriter, r *http.Request) {
		if !secureEqual(r.Header.Get("Authorization"), "Bearer "+c.Token) {
			http.Error(w, "unauthorized", http.StatusUnauthorized)
			return
		}
		mu.Lock()
		defer mu.Unlock()
		if err := save(c.StateFile, state{LastReset: time.Now().UTC()}); err != nil {
			http.Error(w, "state write failed", http.StatusInternalServerError)
			return
		}
		w.WriteHeader(http.StatusNoContent)
	})
	http.HandleFunc("GET /health", func(w http.ResponseWriter, _ *http.Request) { w.WriteHeader(http.StatusNoContent) })
	go func() {
		ticker := time.NewTicker(time.Minute)
		defer ticker.Stop()
		for range ticker.C {
			check(c)
		}
	}()
	log.Printf("listening on %s", c.Listen)
	log.Fatal(http.ListenAndServe(c.Listen, nil))
}
func check(c config) {
	mu.Lock()
	defer mu.Unlock()
	s, err := load(c.StateFile)
	if err != nil {
		log.Printf("state read: %v", err)
		return
	}
	if s.Sent || time.Since(s.LastReset) < c.Interval {
		return
	}
	payload := map[string]any{"content": c.Message}
	if c.MediaURL != "" {
		payload["embeds"] = []any{map[string]any{"image": map[string]string{"url": c.MediaURL}}}
	}
	b, _ := json.Marshal(payload)
	req, err := http.NewRequest(http.MethodPost, c.Webhook+"?wait=true", bytes.NewReader(b))
	if err != nil {
		log.Printf("invalid webhook: %v", err)
		return
	}
	req.Header.Set("Content-Type", "application/json")
	resp, err := http.DefaultClient.Do(req)
	if err != nil {
		log.Printf("delivery: %v", err)
		return
	}
	defer resp.Body.Close()
	if resp.StatusCode < 200 || resp.StatusCode >= 300 {
		log.Printf("Discord returned %s", resp.Status)
		return
	}
	s.Sent = true
	if err := save(c.StateFile, s); err != nil {
		log.Printf("state write after delivery: %v", err)
	}
}
func load(p string) (state, error) {
	b, e := os.ReadFile(p)
	var s state
	if e == nil {
		e = json.Unmarshal(b, &s)
	}
	return s, e
}
func save(p string, s state) error {
	b, e := json.Marshal(s)
	if e != nil {
		return e
	}
	tmp := p + ".tmp"
	if e = os.WriteFile(tmp, b, 0600); e != nil {
		return e
	}
	if e = os.Rename(tmp, p); e != nil {
		return fmt.Errorf("replace state: %w", e)
	}
	return nil
}
func secureEqual(a, b string) bool {
	if len(a) != len(b) {
		return false
	}
	var x byte
	for i := range a {
		x |= a[i] ^ b[i]
	}
	return x == 0
}
func env(k, d string) string {
	if v := strings.TrimSpace(os.Getenv(k)); v != "" {
		return v
	}
	return d
}
