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

package com.tohyas.deskpad;

interface IMouseService {
    const int BACK = 1;
    const int ALL_APPS = 2;
    const int HOME = 3;
    const int RECENTS = 4;
    const int PREVIOUS_APP = 5;
    const int NEXT_APP = 6;
    const int FORWARD = 7;
    const int RESET_ZOOM = 8;

    @nullable String startMouse(boolean uhid) = 1;
    int moveMouse(int dx, int dy) = 2;
    int click(boolean right) = 3;
    String associateDisplay(int displayId) = 4;
    void stopMouse() = 5;
    int setLeftButtonDown(boolean down) = 6;
    int scrollMouse(int horizontal, int vertical) = 7;
    int zoom(int steps) = 8;
    int navigate(int action) = 9;
    @nullable String runPad(int target, IBinder owner, boolean direct) = 10;
    boolean padReady() = 11;
    void destroy() = 16777114;
}
