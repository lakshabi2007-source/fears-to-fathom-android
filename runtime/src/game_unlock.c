/*
 * game_unlock.c - the button UNLOCK ALL ALIENS.
 *
 * GALVAN has a developer's console with the command "Unlock All". On a phone it is hard to open and to type into, so this does the
 * same without it: it finds the game's own command object (or has the game make one) and hands it the command, on the game's main
 * thread, through Unreal's own way of running a function by its name (ProcessEvent). Then it counts the aliens that are unlocked. If
 * the command changed nothing, the game's function "Unlock Character" is run for each alien.
 *
 * Nothing in the game's files is changed. The addresses are those of GALVAN 0.19.4; with another version the button says so.
 */
#define _GNU_SOURCE
#include "w64.h"
#include <pthread.h>
#include <stdatomic.h>
#include <sys/prctl.h>
#include <sys/syscall.h>
#include <sys/uio.h>
#include <unistd.h>

#ifndef UNLOCK_OBJECTS
#define UNLOCK_OBJECTS 0x149404e50ull                     /* the list of all objects, see game_look.c */
#define UNLOCK_NAMES   0x149321300ull                     /* the name table */
#endif
#define RUN_FUNCTION 0x1415bf7d0ull                       /* UObject::ProcessEvent(object, function, parameters) */
#define RUN_SLOT     0x260                                /* its place in an object's table of functions */

void w64_unlock_start(void);
void w64_unlock_state(int out[3]);                        /* 0 nothing, 1 at work, 2 done, 3 not in the game yet, 4 did not work; unlocked; all */
void w64_unlock_tick(CPU *c);                             /* user32.c: on the game's main thread */
_Atomic int w64_unlock_waiting;

static int get(uint64_t at, void *to, size_t n)
{
    struct iovec l = { to, n }, r = { (void *)(uintptr_t)at, n };
    if (at < 0x10000 || syscall(SYS_process_vm_readv, getpid(), &l, 1UL, &r, 1UL, 0UL) != (long)n) { memset(to, 0, n); return 0; }
    return 1;
}
static uint64_t g64(uint64_t a) { uint64_t v; get(a, &v, 8); return v; }
static uint32_t g32(uint64_t a) { uint32_t v; get(a, &v, 4); return v; }
static uint32_t g16(uint64_t a) { uint16_t v; get(a, &v, 2); return v; }
static const char *name_of(uint32_t id, char *b, size_t cap)
{
    const uint64_t block = g64(UNLOCK_NAMES + 0x10 + 8 * (uint64_t)(id >> 16)), at = block + 2 * (uint64_t)(id & 0xFFFF);
    uint16_t h;
    b[0] = 0;
    if (!block || !get(at, &h, 2) || (h & 1)) return b;
    size_t n = h >> 6;
    if (n >= cap) n = cap - 1;
    if (!get(at + 2, b, n)) n = 0;
    b[n] = 0;
    return b;
}
#define NM(at, b) name_of(g32(at), b, sizeof b)
static uint64_t object(uint32_t i)
{
    const uint64_t chunk = g64(g64(UNLOCK_OBJECTS) + 8 * (uint64_t)(i >> 16));
    return chunk ? g64(chunk + 24 * (uint64_t)(i & 0xFFFF)) : 0;
}
static int alive(uint64_t o) { return o && object(g32(o + 0x0C)) == o; }
static int is_a(uint64_t cls, const char *name)
{
    char b[128];
    for (int i = 0; cls && i < 24; i++, cls = g64(cls + 0x40)) if (!strcmp(NM(cls + 0x18, b), name)) return i + 1;
    return 0;
}
static uint64_t function(uint64_t cls, const char *name)
{
    char b[128];
    for (int up = 0; cls && up < 24; up++, cls = g64(cls + 0x40)) {
        uint64_t f = g64(cls + 0x48);
        for (int i = 0; f && i < 4000; i++, f = g64(f + 0x28)) if (!strcmp(NM(f + 0x18, b), name)) return f;
    }
    return 0;
}
static uint64_t variable(uint64_t cls, const char *name)
{
    char b[128];
    for (int up = 0; cls && up < 24; up++, cls = g64(cls + 0x40)) {
        uint64_t p = g64(cls + 0x50);
        for (int i = 0; p && i < 4000; i++, p = g64(p + 0x18)) if (!strcmp(NM(p + 0x20, b), name)) return p;
    }
    return 0;
}

/* ------------------------------------------------------------------ one call on the game's main thread */
static struct { uint64_t obj, fn; uint8_t *parms; } g_job;
static _Atomic int g_done;
void w64_unlock_tick(CPU *c)
{
    if (atomic_load_explicit(&w64_unlock_waiting, memory_order_acquire) != 1) return;
    atomic_store(&w64_unlock_waiting, 0);
    int ok = 0;
    const uint64_t run = alive(g_job.obj) && alive(g_job.fn) ? g64(g64(g_job.obj) + RUN_SLOT) : 0;
    if (run >= 0x140001000ull && run < 0x147255000ull) {
        const uint64_t r[4] = { c->rcx, c->rdx, c->r8, c->r9 };
        w64_call(c, run, 3, g_job.obj, g_job.fn, (uint64_t)(uintptr_t)g_job.parms);
        c->rcx = r[0]; c->rdx = r[1]; c->r8 = r[2]; c->r9 = r[3];
        ok = 1;
    }
    atomic_store_explicit(&g_done, ok ? 1 : -1, memory_order_release);
}
/* Runs it and waits for the end. The parameters stay (they are never freed: the game may still hold something out of them). */
static int run(uint64_t obj, uint64_t fn, uint8_t *parms)
{
    g_job.obj = obj; g_job.fn = fn; g_job.parms = parms;
    atomic_store(&g_done, 0);
    atomic_store_explicit(&w64_unlock_waiting, 1, memory_order_release);
    for (int i = 0; i < 2000; i++) {
        const int d = atomic_load_explicit(&g_done, memory_order_acquire);
        if (d) return d > 0;
        usleep(5000);
    }
    int still = 1;
    if (atomic_compare_exchange_strong(&w64_unlock_waiting, &still, 0)) { w64_log("[unlock] the game's main thread does not answer"); return 0; }
    while (!atomic_load_explicit(&g_done, memory_order_acquire)) usleep(20000);                   /* it has begun: wait for the end */
    return atomic_load(&g_done) > 0;
}

/* ------------------------------------------------------------------ parameters */
#define P_PARM 0x80u
#define P_OUT  0x100u
#define P_RET  0x400u
static uint8_t *room_for(uint64_t fn)
{
    const size_t n = ((size_t)g16(fn + 0xB6) + 64 + 63) & ~(size_t)63;
    uint8_t *p = aligned_alloc(64, n);
    if (p) memset(p, 0, n);
    return p;
}
/* the next parameter of that kind that goes in (out = 0) or comes out (out = 1) */
static uint64_t parm(uint64_t fn, const char *name, const char *kind, int out)
{
    char b[128];
    uint64_t p = g64(fn + 0x50);
    for (int i = 0; p && i < 64; i++, p = g64(p + 0x18)) {
        const uint32_t f = g32(p + 0x38);
        if (!(f & P_PARM)) continue;
        if (out ? !(f & P_OUT) : (f & P_RET) != 0) continue;
        if (name && strcmp(NM(p + 0x20, b), name)) continue;
        if (kind && !strstr(NM(g64(p + 8), b), kind)) continue;
        return p;
    }
    return 0;
}
static int set_parm(uint64_t fn, uint8_t *parms, const char *name, const void *v, size_t n)
{
    const uint64_t p = parm(fn, name, NULL, 0);
    if (!p || g32(p + 0x34) < n) return 0;
    memcpy(parms + g32(p + 0x44), v, n);
    return 1;
}
static void tell_function(uint64_t fn)
{
    char line[900], b[128], k[64];
    int n = snprintf(line, sizeof line, "%s(", NM(fn + 0x18, b));
    uint64_t p = g64(fn + 0x50);
    for (int i = 0; p && i < 24 && n < (int)sizeof line - 220; i++, p = g64(p + 0x18)) {
        const uint32_t f = g32(p + 0x38);
        if (f & P_PARM) n += snprintf(line + n, sizeof line - (size_t)n, "%s%s %s", f & P_OUT ? " out " : " ", NM(g64(p + 8), k), NM(p + 0x20, b));
    }
    w64_log("[unlock]   %s )", line);
}

/* ------------------------------------------------------------------ the list of aliens */
typedef struct { uint64_t at, tags; } alien_t;            /* its key (40 bytes: which file it is) and its tags */
static int has_tag(uint64_t tags, const char *yes, const char *no)
{
    char b[128];
    const uint64_t d = g64(tags); const int n = (int)g32(tags + 8);
    for (int i = 0; i < n && i < 32; i++) if (strcasestr(NM(d + 8 * (uint64_t)i, b), yes) && !(no && strcasestr(b, no))) return 1;
    return 0;
}
static int aliens(uint64_t game, uint64_t cls, alien_t *to, int cap)
{
    char b[128];
    const uint64_t p = variable(cls, "Transformations");
    if (!p) return 0;
    const uint64_t at = game + g32(p + 0x44), d = g64(at);
    const int n = (int)g32(at + 8), vo = (int)g32(p + 0x80), sz = (int)g32(p + 0x8C);
    int m = 0;
    if (sz < 48 || sz > 4096 || vo < 40 || vo + 32 > sz) return 0;
    for (int i = 0; i < n && i < 1000 && m < cap; i++) {
        const uint64_t e = d + (uint64_t)i * (uint64_t)sz;
        if (!*NM(e + 16, b) || !strcmp(b, "None")) continue;
        to[m++] = (alien_t){ e, e + (uint64_t)vo };
    }
    return m;
}
static int count_open(const alien_t *a, int n)
{
    int m = 0;
    for (int i = 0; i < n; i++) m += has_tag(a[i].tags, "unlocked", NULL) || has_tag(a[i].tags, "purchased", NULL);
    return m;
}
/* which tags there are, and how often: tells whether something changed */
static void tell_tags(const char *when, const alien_t *a, int n)
{
    static struct { char s[96]; int n; } t[40];
    char line[1400], b[128];
    int m = 0, k = 0, none = 0;
    for (int i = 0; i < n; i++) {
        const uint64_t d = g64(a[i].tags); const int c = (int)g32(a[i].tags + 8);
        none += c == 0;
        for (int j = 0; j < c && j < 32; j++) {
            int x = 0;
            NM(d + 8 * (uint64_t)j, b);
            while (x < m && strncmp(t[x].s, b, sizeof t[x].s - 1)) x++;
            if (x == m) { if (m == 40) continue; snprintf(t[m].s, sizeof t[m].s, "%.95s", b); t[m++].n = 0; }
            t[x].n++;
        }
    }
    line[0] = 0;
    for (int i = 0; i < m && k < (int)sizeof line - 120; i++) k += snprintf(line + k, sizeof line - (size_t)k, " %s x%d", t[i].s, t[i].n);
    w64_log("[unlock] %s: %d aliens, %d unlocked, %d without a tag; tags:%s", when, n, count_open(a, n), none, line);
}

/* ------------------------------------------------------------------ */
static _Atomic int g_state, g_have, g_all;
static uint64_t g_game, g_statics, g_actor, g_command;    /* the game's main object, Unreal's helper, a command object, its class */
static void look(void)
{
    char a[128], b[128];
    const uint32_t num = g32(UNLOCK_OBJECTS + 0x14);
    int deep = 0;
    g_game = g_statics = g_actor = g_command = 0;
    if (num < 1000 || num > 8000000) return;
    for (uint32_t i = 0; i < num; i++) {
        const uint64_t o = object(i), k = o ? g64(o + 0x10) : 0;
        if (!k) continue;
        const int first = (g32(o + 8) & 0x10) != 0;       /* the pattern of its class, not a real one */
        NM(k + 0x18, a);
        if (!strcmp(a, "Galvan_GameInstance_C")) { if (!first) g_game = o; }
        else if (!strcmp(a, "GameplayStatics")) { if (first) g_statics = o; }
        else if (!strcmp(a, "BlueprintGeneratedClass")) {
            const int up = is_a(o, "ConsoleCommands_C");
            if (up > deep && strncmp(NM(o + 0x18, b), "SKEL_", 5) && strncmp(b, "REINST", 6)) { deep = up; g_command = o; }
        } else if (!first && strstr(a, "Command") && is_a(k, "ConsoleCommands_C")) g_actor = o;
    }
}
static uint64_t spawn(uint64_t cls)
{
    const uint64_t k = g64(g_statics + 0x10), begin = function(k, "BeginDeferredActorSpawnFromClass"), finish = function(k, "FinishSpawningActor");
    uint8_t *p = begin ? room_for(begin) : NULL, *q = finish ? room_for(finish) : NULL;
    _Alignas(16) double place[12] = { 0, 0, 0, 1, 0, 0, 0, 0, 1, 1, 1, 0 };       /* turned by, moved by, size */
    const uint8_t always = 1;
    if (!p || !q || !set_parm(begin, p, "WorldContextObject", &g_game, 8) || !set_parm(begin, p, "ActorClass", &cls, 8)
        || !set_parm(begin, p, "SpawnTransform", place, sizeof place)) { w64_log("[unlock] no way to make a command object"); return 0; }
    set_parm(begin, p, "CollisionHandlingOverride", &always, 1);
    const uint64_t ret = parm(begin, NULL, "Object", 1);
    if (!ret || !run(g_statics, begin, p)) return 0;
    const uint64_t actor = *(uint64_t *)(void *)(p + g32(ret + 0x44));
    if (!alive(actor) || !set_parm(finish, q, "Actor", &actor, 8) || !set_parm(finish, q, "SpawnTransform", place, sizeof place)) return 0;
    if (!run(g_statics, finish, q)) return 0;
    return alive(actor) ? actor : 0;
}
static int command(uint64_t actor, uint64_t fn, const char *text)
{
    const uint64_t s = parm(fn, NULL, "StrProperty", 0);
    uint8_t *p = s ? room_for(fn) : NULL;
    const int32_t n = (int32_t)strlen(text) + 1;
    uint16_t *w = calloc((size_t)n, 2);
    if (!p || !w) return 0;
    for (int i = 0; i < n; i++) w[i] = (uint8_t)text[i];
    struct { uint64_t d; int32_t n, max; } v = { (uint64_t)(uintptr_t)w, n, n };
    memcpy(p + g32(s + 0x44), &v, sizeof v);
    const int ok = run(actor, fn, p);
    w64_log("[unlock] command \"%s\": %s", text, ok ? "given" : "not given");
    return ok;
}
static void by_command(void)
{
    char b[128];
    uint64_t cls = g_actor ? g64(g_actor + 0x10) : 0;
    if (!g_actor) {
        const uint64_t ask = function(g64(g_game + 0x10), "BPI_Get_Console_Class"), out = ask ? parm(ask, NULL, "Class", 1) : 0;
        uint8_t *p = out ? room_for(ask) : NULL;
        if (p && !strstr(NM(g64(out + 8), b), "Soft") && run(g_game, ask, p)) {
            const uint64_t is = *(uint64_t *)(void *)(p + g32(out + 0x44));
            w64_log("[unlock] the game's console class: %s", is ? NM(is + 0x18, b) : "none");
            if (is_a(is, "ConsoleCommands_C")) g_command = is;
        }
        if (g_command && g_statics && (g_actor = spawn(g_command))) { cls = g64(g_actor + 0x10); sleep(1); }
        w64_log("[unlock] command object: %s", g_actor ? "made" : g_command ? "could not be made" : "the game has not loaded it");
    }
    if (!cls) return;
    w64_log("[unlock] command object %s", NM(cls + 0x18, b));
    static const char *const names[] = { "BPI_RunCommand", "Run Command", "Execute Command", "ParseCommand", "CanUseCommand", "Unlock", "Unlock_Override" };
    uint64_t fn = 0;
    for (size_t i = 0; i < sizeof names / sizeof *names; i++) {
        const uint64_t f = function(cls, names[i]);
        if (!f) continue;
        tell_function(f);
        if (!fn && i < 3 && parm(f, NULL, "StrProperty", 0)) fn = f;
    }
    if (!fn) { w64_log("[unlock] no function takes a command"); return; }
    static const char *const all[] = { "Unlock All", "Unlock All Character", "Unlock All Ability" };
    for (size_t i = 0; i < sizeof all / sizeof *all && alive(g_actor); i++) { command(g_actor, fn, all[i]); usleep(700000); }
}
static void one_by_one(uint64_t cls, const alien_t *a, int n)
{
    char b[128];
    const uint64_t fn = function(cls, "Unlock Character"), key = fn ? parm(fn, NULL, "SoftObjectProperty", 0) : 0;
    if (fn) tell_function(fn);
    if (!key || g32(key + 0x34) != 40) { w64_log("[unlock] no function for a single alien"); return; }
    int m = 0;
    for (int i = 0; i < n; i++) {
        if (has_tag(a[i].tags, "unlocked", NULL)) continue;
        uint8_t *p = room_for(fn);
        if (!p || !get(a[i].at, p + g32(key + 0x44), 40)) return;
        NM(a[i].at + 16, b);
        if (!run(g_game, fn, p)) { w64_log("[unlock] stopped at %s", b); return; }
        m++;
        usleep(60000);
        if (atomic_load(&g_state) != 1) return;
    }
    w64_log("[unlock] %d aliens one by one", m);
}
static void *unlock_main(void *u)
{
    (void)u;
    prctl(PR_SET_NAME, "IO-unlock", 0, 0, 0);
    static alien_t a[512];
    static const uint8_t is[] = { 0x40, 0x55, 0x56, 0x57, 0x41, 0x54, 0x41, 0x55, 0x41, 0x56, 0x41, 0x57, 0x48, 0x81, 0xEC, 0x00 };
    int result = 4;
    if (g_nmods <= 0 || g_mods[0].base != 0x140000000ull || g_mods[0].size < 0x9f00000 || memcmp((void *)(uintptr_t)RUN_FUNCTION, is, sizeof is)) {
        w64_log("[unlock] another version of the game");
        goto end;
    }
    look();
    uint64_t cls = g_game ? g64(g_game + 0x10) : 0;
    int n = cls ? aliens(g_game, cls, a, 512) : 0;
    if (!n) { w64_log("[unlock] no list of aliens yet"); result = 3; goto end; }
    if (g64(g64(g_game) + RUN_SLOT) != RUN_FUNCTION) { w64_log("[unlock] the game's table of functions is another one"); goto end; }
    tell_tags("before", a, n);
    int before = count_open(a, n), now;
    atomic_store(&g_all, n); atomic_store(&g_have, before);
    if (before < n) {
        by_command();
        sleep(2);
        n = aliens(g_game, cls, a, 512); now = count_open(a, n);
        tell_tags("after the command", a, n);
        if (now < n) {
            one_by_one(cls, a, n);
            sleep(1);
            n = aliens(g_game, cls, a, 512); now = count_open(a, n);
            tell_tags("after one by one", a, n);
        }
    } else now = before;
    atomic_store(&g_all, n); atomic_store(&g_have, now);
    result = n && now == n ? 2 : 4;
end:
    atomic_store(&g_state, result);
    return NULL;
}
void w64_unlock_start(void)
{
    pthread_t t;
    if (atomic_exchange(&g_state, 1) == 1) return;
    atomic_store(&g_have, 0); atomic_store(&g_all, 0);
    if (pthread_create(&t, NULL, unlock_main, NULL)) atomic_store(&g_state, 4); else pthread_detach(t);
}
void w64_unlock_state(int out[3]) { out[0] = atomic_load(&g_state); out[1] = atomic_load(&g_have); out[2] = atomic_load(&g_all); }
