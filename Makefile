.DEFAULT_GOAL := help

IDE_PATH ?= $(if $(PHPSTORM_PATH),$(PHPSTORM_PATH),/Applications/PhpStorm.app)
IDE_HOME := $(patsubst %/,%,$(IDE_PATH))
ifeq ($(suffix $(IDE_HOME)),.app)
JAVA_HOME ?= $(IDE_HOME)/Contents/jbr/Contents/Home
else
JAVA_HOME ?= $(IDE_HOME)/jbr
endif
export IDE_PATH JAVA_HOME

ifeq ($(AI),1)
GRADLE := @./gradlew --quiet --console=plain
else
GRADLE := ./gradlew
endif

.PHONY: help test build zip run-ide check verify-plugin sign-plugin verify-signature clean

help:
	@printf '%s\n' \
	  'Usage: make <target> [AI=1] [IDE_PATH=/path/to/IDE] [JAVA_HOME=/path/to/jdk]' \
	  '' \
	  'Targets:' \
	  '  help     Show available commands (default)' \
	  '  test     Run headless unit tests' \
	  '  build    Run checks and build the plugin ZIP' \
	  '  zip      Build the plugin ZIP without running tests' \
	  '  run-ide  Launch the sandbox IDE' \
	  '  check    Run Gradle verification tasks' \
	  '  verify-plugin  Check binary compatibility against IDE_PATH' \
	  '  sign-plugin  Build and sign the plugin ZIP using .signing/ credentials' \
	  '  verify-signature  Sign the plugin ZIP and verify its signature' \
	  '  clean    Remove build output' \
	  '' \
	  'AI=1 suppresses command echo and Gradle progress output; errors remain visible.'

test:
	$(GRADLE) test

build:
	$(GRADLE) build buildPlugin

zip:
	$(GRADLE) buildPlugin

run-ide:
	$(GRADLE) runIde

check:
	$(GRADLE) check

verify-plugin:
	$(GRADLE) verifyPlugin

sign-plugin:
	@test -n "$$PLUGIN_SIGNING_PASSWORD" || { echo 'Set PLUGIN_SIGNING_PASSWORD before signing.' >&2; exit 1; }
	$(GRADLE) signPlugin

verify-signature:
	@test -n "$$PLUGIN_SIGNING_PASSWORD" || { echo 'Set PLUGIN_SIGNING_PASSWORD before signing.' >&2; exit 1; }
	$(GRADLE) verifyPluginSignature

clean:
	$(GRADLE) clean
