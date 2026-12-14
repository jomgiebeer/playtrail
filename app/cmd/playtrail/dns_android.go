package main

import (
	"context"
	"net"
	"os"
	"strings"
	"time"
)

// Android has no /etc/resolv.conf, so the pure-Go resolver would ask 127.0.0.1:53 and fail.
// PLAYTRAIL_DNS (comma-separated, set by the app from the phone's network) wins; public servers are the fallback.
func init() {
	servers := []string{"1.1.1.1:53", "8.8.8.8:53"}
	if v := os.Getenv("PLAYTRAIL_DNS"); v != "" {
		servers = nil
		for _, s := range strings.Split(v, ",") {
			if s = strings.TrimSpace(s); s != "" {
				servers = append(servers, net.JoinHostPort(strings.Trim(s, "[]"), "53"))
			}
		}
		servers = append(servers, "1.1.1.1:53")
	}
	net.DefaultResolver = &net.Resolver{
		PreferGo: true,
		Dial: func(ctx context.Context, network, _ string) (net.Conn, error) {
			d := net.Dialer{Timeout: 5 * time.Second}
			var err error
			for _, s := range servers {
				var c net.Conn
				if c, err = d.DialContext(ctx, network, s); err == nil {
					return c, nil
				}
			}
			return nil, err
		},
	}
}
