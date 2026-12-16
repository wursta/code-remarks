.DEFAULT_GOAL := help

IDE_PATH ?= $(if $(PHPSTORM_PATH),$(PHPSTORM_PATH),/Applications/PhpStorm.app)
IDE_HOME := $(patsubst %/,%,$(IDE_PATH))
ifeq ($(suffix $(IDE_HOME)),.app)
JAVA_HOME ?= $(IDE_HOME)/Contents/jbr/Contents/Home
else
JAVA_HOME ?= $(IDE_HOME)/jbr
endif
export IDE_PATH JAVA_HOME PLUGIN_ZIP

ifeq ($(AI),1)
GRADLE := @./gradlew --quiet --console=plain
else
GRADLE := ./gradlew
endif

.PHONY: help test build zip release publish-plugin run-ide check verify-plugin sign-plugin verify-signature clean

help:
	@printf '%s\n' \
	  'Usage: make <target> [AI=1] [IDE_PATH=/path/to/IDE] [JAVA_HOME=/path/to/jdk]' \
	  '' \
	  'Targets:' \
	  '  help     Show available commands (default)' \
	  '  test     Run headless unit tests' \
	  '  build    Run checks and build the plugin ZIP' \
	  '  zip      Build the plugin ZIP without running tests' \
	  '  release  Run checks, build and sign the ZIP, and verify its signature' \
	  '  publish-plugin  Upload an existing signed ZIP (requires PLUGIN_ZIP=/path/to/plugin.zip)' \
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

define run-signing-gradle
	@bash -c 'if [ -z "$$PLUGIN_SIGNING_PASSWORD" ]; then \
		if [ ! -t 0 ]; then echo "Set PLUGIN_SIGNING_PASSWORD when signing non-interactively." >&2; exit 1; fi; \
		read -r -s -p "Signing key password: " PLUGIN_SIGNING_PASSWORD; result=$$?; echo >&2; \
		if [ "$$result" -ne 0 ] || [ -z "$$PLUGIN_SIGNING_PASSWORD" ]; then echo "Signing key password is required." >&2; exit 1; fi; \
	fi; export PLUGIN_SIGNING_PASSWORD; exec ./gradlew $(if $(filter 1,$(AI)),--quiet --console=plain) $(1)'
endef

sign-plugin:
	$(call run-signing-gradle,signPlugin)

release:
	$(call run-signing-gradle,build verifyPlugin verifyPluginSignature)

publish-plugin:
	@bash -c 'if [ -z "$$PLUGIN_ZIP" ]; then echo "Specify the prepared signed ZIP with PLUGIN_ZIP=/path/to/plugin.zip." >&2; exit 1; fi; \
		if [ ! -f "$$PLUGIN_ZIP" ]; then echo "Plugin ZIP not found: $$PLUGIN_ZIP" >&2; exit 1; fi; \
		if [ -z "$$PUBLISH_TOKEN" ]; then \
			if [ ! -t 0 ]; then echo "Set PUBLISH_TOKEN when publishing non-interactively." >&2; exit 1; fi; \
			read -r -s -p "Marketplace token: " PUBLISH_TOKEN; result=$$?; echo >&2; \
			if [ "$$result" -ne 0 ] || [ -z "$$PUBLISH_TOKEN" ]; then echo "Marketplace token is required." >&2; exit 1; fi; \
		fi; export PUBLISH_TOKEN; exec ./gradlew $(if $(filter 1,$(AI)),--quiet --console=plain) publishPlugin'

verify-signature:
	$(call run-signing-gradle,verifyPluginSignature)

clean:
	$(GRADLE) clean
