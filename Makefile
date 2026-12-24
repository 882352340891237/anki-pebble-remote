# make           builds both apps
# make test      runs all tests on this computer (about 2 minutes, no phone or watch needed)
# AGENTS.md says what has to be installed.

all: watch phone

watch:
	cd watchapp && pebble build

phone:
	sh helper/build.sh

test: test-wording test-watch test-phone

test-wording:
	sh tests/wording/run.sh

test-watch:
	sh tests/watch/run.sh

test-phone:
	sh tests/phone/run.sh

clean:
	rm -rf build helper/build watchapp/build

.PHONY: all watch phone test test-wording test-watch test-phone clean
