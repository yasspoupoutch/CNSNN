#!/usr/bin/env sh
# Swift flags for CI builds (Scripts/ci_watch.sh): report every function body or expression that takes
# over 300 ms to type-check, and turn one that takes over 2 min into an error at its line (the default is
# 10 min, enough to make a build look stuck). Warnings only otherwise: the app built is the same.
echo "-Xfrontend -warn-long-function-bodies=300 -Xfrontend -warn-long-expression-type-checking=300 -Xfrontend -solver-expression-time-threshold=120"
