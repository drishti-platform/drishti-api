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

The format (the same rules as the Java ``SettingsFile``): ``read``, ``read_all``, ``files``, ``check``, ``pop_option``; profiles
(``profile_path``, ``pop_profile``, ``with_profiles``, ``home_value``); the server's address (``server_url``, ``SERVER_KEY``, the retired
names ``RETIRED_ENV``); the trust rule of the launch roots (``ROOT_VARS``, ``inside``, ``foreign_vars``, ``drop_foreign_vars``,
``names_home``). The layers of one install (``DRISHTI_ENVS``: ``base.ini``, ``<app>.ini``, ``secrets.ini``): ``layered``, ``named``,
``write_app``, ``app_problems`` and their rules. Precedence everywhere: command line > environment > file > default. Standard library only."""
from __future__ import annotations

from drishti_sdk.settings._format import (HOME_PLACEHOLDER, NO_DEFAULT_TARGET, PROFILES, PROPERTY, RETIRED_ENV, ROOT_VARS, SERVER_KEY,
                                          SettingsError, check, drop_foreign_vars, files, foreign_vars, home_value, inside, names_home,
                                          pop_option, pop_profile, profile_path, read, read_all, retired_env, server_url, with_profiles)
from drishti_sdk.settings._layers import (APP_KEYS, BASE, ENVS, FORBIDDEN_IN_APP, RESERVED, SECRETS, LayerError, app_file, app_problems,
                                          check_app, envs_dir, forbidden, layered, named, write_app)

__all__ = [
    # the format
    "PROPERTY", "SettingsError", "check", "files", "read", "read_all", "pop_option",
    # profiles and the install folder
    "PROFILES", "HOME_PLACEHOLDER", "profile_path", "pop_profile", "with_profiles", "home_value",
    # the server's address
    "SERVER_KEY", "RETIRED_ENV", "retired_env", "NO_DEFAULT_TARGET", "server_url",
    # the launch roots and the trust rule
    "ROOT_VARS", "names_home", "inside", "foreign_vars", "drop_foreign_vars",
    # the layers of one install
    "ENVS", "BASE", "SECRETS", "RESERVED", "FORBIDDEN_IN_APP", "APP_KEYS", "LayerError", "envs_dir", "check_app", "app_file", "layered",
    "named", "forbidden", "write_app", "app_problems",
]
