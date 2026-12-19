# Project Drishti · Any data. Any domain. One grammar.
#
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>.
# All rights reserved.
#
# PROPRIETARY AND CONFIDENTIAL.
#
# This file is the confidential and proprietary property of Ashutosh Sinha.
# Unauthorised copying, use, modification, distribution or disclosure of this
# file, via any medium, is strictly prohibited except with the express prior
# written permission of the copyright holder.
#
# See the LICENSE file in the root of this repository for the full terms.

"""Drishti settings, one implementation for the framework's console and tools and for every application (API 1.0, frozen: the names in
``drishti_sdk/surface.txt``).

The format (the same rules as the Java ``SettingsFile``): ``read``, ``read_all``, ``files``, ``check``; profiles (``profile_path``,
``with_profiles``, ``home_value``); the server's address (``server_url``, ``SERVER_KEY``). What only the launchers read (``--settings``,
``--profile``, the retired names, the trust rule of the launch roots) is ``drishti_sdk._launcher``, outside the promise.
The layers of one install (``DRISHTI_ENVS``: ``base.ini``, ``<app>.ini``, ``secrets.ini``): ``layered``, ``named``,
``write_app``, ``app_problems`` and their rules. Precedence everywhere: command line > environment > file > default. Standard library only."""
from __future__ import annotations

from drishti_sdk.settings._format import (PROFILES, PROPERTY, SERVER_KEY, SettingsError, check, files, home_value, profile_path, read,
                                          read_all, server_url, with_profiles)
from drishti_sdk.settings._layers import (APP_KEYS, BASE, ENVS, FORBIDDEN_IN_APP, RESERVED, SECRETS, LayerError, app_file, app_problems,
                                          check_app, envs_dir, forbidden, layered, named, write_app)

__all__ = [
    # the format
    "PROPERTY", "SettingsError", "check", "files", "read", "read_all",
    # profiles and the install folder
    "PROFILES", "profile_path", "with_profiles", "home_value",
    # the server's address
    "SERVER_KEY", "server_url",
    # the layers of one install
    "ENVS", "BASE", "SECRETS", "RESERVED", "FORBIDDEN_IN_APP", "APP_KEYS", "LayerError", "envs_dir", "check_app", "app_file", "layered",
    "named", "forbidden", "write_app", "app_problems",
]
