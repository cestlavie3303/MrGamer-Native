#!/bin/bash
# Wrapper script for ara - sets terminal dimensions to avoid TTY error
COLUMNS=${COLUMNS:-120}
LINES=${LINES:-40}
/tmp/ara "$@"
