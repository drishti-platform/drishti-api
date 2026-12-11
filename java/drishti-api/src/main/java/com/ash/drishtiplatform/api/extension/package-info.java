/*
 * Project Drishti · Any data. Any domain. One grammar.
 *
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>.
 * All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL.
 *
 * This file is the confidential and proprietary property of Ashutosh Sinha.
 * Unauthorised copying, use, modification, distribution or disclosure of this
 * file, via any medium, is strictly prohibited except with the express prior
 * written permission of the copyright holder.
 *
 * See the LICENSE file in the root of this repository for the full terms.
 */
/**
 * The live contributions of loaded modules: {@link com.ash.drishtiplatform.api.extension.Extensions} holds the objects a module adds to one of
 * the kernel's extension types while it is loaded, so every collection point of the kernel sees them the moment they are added and not
 * after they are withdrawn. Only the kernel's module host adds; the action it gets back withdraws.
 */
package com.ash.drishtiplatform.api.extension;
