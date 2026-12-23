// The deck list: a tree that starts closed. Select opens a parent, and starts it once it is open.
// If no review is open the watch asks for the list, and starts a deck by its line number.
#include "app.h"

static char s_decks_buf[1024];
static bool s_moved;  // the selection isn't the one the list came with

bool deck_has_kids(int n) { return n + 1 < app.deck_count && app.decks[n + 1].depth > app.decks[n].depth; }

// A line shows when every deck above it in the tree is open.
bool deck_shown(int n) {
  int d = app.decks[n].depth;
  for (int i = n - 1; i >= 0 && d > 0; i--) {
    if (app.decks[i].depth < d) {
      if (!app.decks[i].open) return false;
      d = app.decks[i].depth;
    }
  }
  return true;
}

static int deck_parent(int n) {
  for (int i = n - 1; i >= 0; i--) if (app.decks[i].depth < app.decks[n].depth) return i;
  return -1;
}

// Reads the deck list, one "depth\tname\tcards left" per line, and shows it. A leading "*" marks the deck
// to select first (its parents are opened); "g" marks a deck that can't start now.
// During a review the old list shows until this one comes: then a selection made in it stays, and if a
// deck was picked from it already, the list doesn't come back.
void show_decks(const char *text) {
  int star = -1, sel = app.deck_sel;
  char was[48] = "";
  bool was_open = false;
  if (app.deck_list && s_moved && sel < app.deck_count) {
    strncpy(was, app.decks[sel].name, sizeof(was) - 1);
    was_open = app.decks[sel].open;
  }
  strncpy(s_decks_buf, text, sizeof(s_decks_buf) - 1);
  app.deck_count = 0;
  for (char *p = s_decks_buf; *p && app.deck_count < MAX_DECKS;) {
    char *nl = strchr(p, '\n');
    if (nl) *nl = '\0';
    if (*p == '*') { star = app.deck_count; p++; }
    char *tab = strchr(p, '\t');
    bool grey = *p == 'g';
    Deck *d = &app.decks[app.deck_count++];
    *d = (Deck){ .name = tab ? tab + 1 : p, .depth = tab ? atoi(grey ? p + 1 : p) : 0, .due = -1, .grey = grey };
    char *tab2 = tab ? strchr(tab + 1, '\t') : NULL;
    if (tab2) { *tab2 = '\0'; d->due = (int16_t)atoi(tab2 + 1); }
    if (!nl) break;
    p = nl + 1;
  }
  if (was[0]) {
    int same = sel < app.deck_count && strncmp(app.decks[sel].name, was, sizeof(was) - 1) == 0 ? sel : -1;
    for (int i = 0; i < app.deck_count && same < 0; i++) if (strncmp(app.decks[i].name, was, sizeof(was) - 1) == 0) same = i;
    if (same >= 0) { star = same; app.decks[same].open = was_open; }
  }
  s_moved = false;
  app.deck_sel = app.deck_top = 0;
  if (star >= 0) {
    app.deck_sel = star;
    for (int n = deck_parent(star); n >= 0; n = deck_parent(n)) app.decks[n].open = true;
  }
  app.deck_list = app.deck_count > 0 && !app.opening[0];
}

void deck_move(int d) {
  int n = app.deck_sel;
  for (int i = 0; i < app.deck_count; i++) {
    n = (n + d + app.deck_count) % app.deck_count;
    if (deck_shown(n)) break;
  }
  app.deck_sel = n;
  s_moved = true;
  if (app.status == ST_UNLOCK || app.status == ST_NO_DECK || app.status == ST_NONE_DUE) app.status = ST_READY;  // seen; moving on
  redraw();
}

// Select: a closed parent opens; anything else starts.
void deck_select(void) {
  int n = app.deck_sel;
  if (deck_has_kids(n) && !app.decks[n].open) { app.decks[n].open = s_moved = true; redraw(); return; }
  app.deck_list = s_moved = false;
  strncpy(app.opening, app.decks[n].name, sizeof(app.opening) - 1);
  if (app.display & DISP_START_KEEP) app.follow_pending = true;
  send_input(START_DECK_BASE + n);
  redraw();
}

// Back: closes the open parent the selection is in, then the list.
void deck_back(void) {
  int n = app.deck_sel;
  s_moved = true;
  if (deck_has_kids(n) && app.decks[n].open) { app.decks[n].open = false; redraw(); return; }
  int p = deck_parent(n);
  if (p >= 0) { app.decks[p].open = false; app.deck_sel = p; redraw(); return; }
  window_stack_pop(true);  // the list is the first screen: Back leaves, like any app
}
