#!/usr/bin/env python3
"""Repository entry point for the MCHeli Overdrive vehicle toolkit."""
import sys

sys.dont_write_bytecode = True

from mcho_toolkit.cli import main

if __name__ == "__main__":
    raise SystemExit(main())
