// Modified by Syracuse77 for DeX Touch Pro.
// Copyright 2026 Paul Gratz
//
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
//
//     http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing, software
// distributed under the License is distributed on an "AS IS" BASIS,
// WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
// See the License for the specific language governing permissions and
// limitations under the License.
//
// Modifications Copyright 2026 Tohya Sugano.

// Modified for DeX Touch Pro mouse validation.

package com.tohyas.deskpad

object UinputNative {
    @JvmStatic external fun openMouse(uhid: Boolean): Int
    @JvmStatic external fun moveMouse(dx: Int, dy: Int): Int
    @JvmStatic external fun scrollMouse(horizontal: Int, vertical: Int): Int
    @JvmStatic external fun button(right: Boolean, down: Boolean): Int
    @JvmStatic external fun closeMouse()
    @JvmStatic external fun openTouch(path: String, name: String, vendor: Int, product: Int, axes: IntArray, exclusive: Boolean): Int
    @JvmStatic external fun readTouch(fd: Int, values: IntArray): Int
    @JvmStatic external fun closeTouch(fd: Int)
}
