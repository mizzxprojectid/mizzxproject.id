package com.example.shizuku;

import android.os.Bundle;

interface IShellUserService {
    void destroy() = 16777114;
    Bundle executeShell(String scriptOrCommand, boolean isScriptFile) = 1;
}
