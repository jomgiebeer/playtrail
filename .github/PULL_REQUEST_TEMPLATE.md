## What changed

<!-- Describe what this pull request changes and why. Link the related issue if there is one. -->

## Checklist

- [ ] `gofmt -l .`, `go vet ./...` and `go test ./...` pass in `app/`
- [ ] Added or updated tests for the change (if applicable)
- [ ] Any new user-facing text uses `tr('...')` with a Dutch translation (`node app/web/nl-check.mjs` reports `0 without Dutch`)
- [ ] Bumped `SHELL` in `app/web/static/sw.js` if frontend files changed
- [ ] No real listening data, passwords, API keys or private addresses included
