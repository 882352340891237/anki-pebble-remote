// How long the cards left will take. The pace comes from the phone's own counts: each time the cards left
// go down, that's a card done. (A card marked Again comes back and doesn't count, which is right here.)
#include "app.h"

// The pace is remembered for the last few decks, plus one for all decks together (slot 0, key 0), so there
// is a time to go from the first card. A card that took over 2 minutes counts as 2, so a pause doesn't skew it.
#define PACE_CAP_S 120

static int s_done;             // cards done this session, going by the counts
static int s_left_total = -1;  // last total seen, -1 = none yet
static time_t s_drop_at;       // when the total last went down (or was first seen)

static uint32_t deck_key(void) {
  uint32_t h = 5381;
  for (const char *p = app.card_tag; *p; p++) {
    if (p[0] == ' ' && (unsigned char)p[1] == 0xC2) break;  // stop at " · question"
    h = h * 33 + (unsigned char)*p;
  }
  return h ? h : 1;  // 0 is the all-decks slot
}

static Pace *pace_slot(uint32_t key, bool make) {
  for (int i = 0; i < PACE_SLOTS; i++) if (app.pace[i].key == key && (app.pace[i].n || key == 0)) return &app.pace[i];
  if (!make) return NULL;
  int old = 1;  // reuse the least-used deck slot (slot 0 stays all decks)
  for (int i = 2; i < PACE_SLOTS; i++) if (app.pace[i].n < app.pace[old].n) old = i;
  app.pace[old] = (Pace){ .key = key, .tenths = 0, .n = 0 };
  return &app.pace[old];
}

static void pace_add(Pace *p, int secs) {
  if (secs > PACE_CAP_S) secs = PACE_CAP_S;
  if (secs < 1) secs = 1;
  int t = secs * 10, k = p->n < 10 ? p->n + 1 : 10;  // a plain average at first, then the last ~10 weigh most
  p->tenths = (uint16_t)((p->tenths * (k - 1) + t) / k);
  if (p->n < 60000) p->n++;
}

// Seconds per card to use for the estimate, or -1 if there's nothing to go on yet.
static int pace_secs(int session_secs) {
  Pace *d = app.card_tag[0] ? pace_slot(deck_key(), false) : NULL;
  if (d && d->n >= 3) return (d->tenths + 5) / 10;
  if (app.pace[0].n >= 3) return (app.pace[0].tenths + 5) / 10;
  if (s_done >= 3) return session_secs / s_done;
  return -1;
}

// The next count is the first of another deck, perhaps: not a drop in the last one's.
void pace_reset(void) { s_left_total = -1; }

// The phone sent new counts.
void left_changed(int total) {
  time_t now = time(NULL);
  if (s_left_total < 0 || total > s_left_total + 5) {  // first count, or another deck: start timing here
    s_left_total = total; s_drop_at = now; return;
  }
  int d = s_left_total - total;
  s_left_total = total;
  if (d <= 0) return;  // same or one more (an undo, or a card due again)
  if (d > 5) { s_drop_at = now; return; }  // a jump: a bury, a deck change; not a pace sample
  int each = (int)(now - s_drop_at) / d;
  s_drop_at = now;
  s_done += d;
  app.pace[0].key = 0;
  for (int i = 0; i < d; i++) {
    pace_add(&app.pace[0], each);
    if (app.card_tag[0]) pace_add(pace_slot(deck_key(), true), each);
  }
  if (app.pace[0].n % 10 < (unsigned)d) persist_write_data(PERSIST_PACE, app.pace, sizeof(app.pace));  // not only at exit
}

// A rough time to go in minutes, from the cards left and the pace; -1 if there's nothing to go on.
int minutes_to_go(void) {
  if (!app.left_known) return -1;
  int ss = (int)(time(NULL) - app.session_start);
  int pace = pace_secs(ss < 0 ? 0 : ss);
  if (pace <= 0) return -1;
  int m = ((app.left[0] + app.left[1] + app.left[2]) * pace + 59) / 60;
  return m > 999 ? 999 : m;
}
