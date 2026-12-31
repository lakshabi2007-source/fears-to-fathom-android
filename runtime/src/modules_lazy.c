/*
 * modules_lazy.c - Module layout table for Fears To Fathom (Unity, Win64, D3D11) Lazy JIT build.
 * Optional DLLs missing from the game folder are skipped; only the executable is required.
 */
#ifdef W64_LAZY_JIT
#include "w64_gen.h"

static const uint32_t k_zero_disp = 0;

const w64_modspec_t w64_modspecs[] = {
    { "Fears To Fathom", "Fears To Fathom.exe", 0x140000000ull, NULL, &k_zero_disp, NULL, 0 },
    { "UnityPlayer", "UnityPlayer.dll", 0x180000000ull, NULL, &k_zero_disp, NULL, 0 },
    { "GameAssembly", "GameAssembly.dll", 0x190000000ull, NULL, &k_zero_disp, NULL, 0 },
    { "mono-2.0-bdwgc", "MonoBleedingEdge/EmbedRuntime/mono-2.0-bdwgc.dll", 0x1a0000000ull, NULL, &k_zero_disp, NULL, 0 },
};

const int w64_nmodspecs = (int)(sizeof(w64_modspecs) / sizeof(w64_modspecs[0]));
#endif /* W64_LAZY_JIT */
