#include "pace.h"
#include "card.h"

// The pace is remembered for the last few decks, plus one for all decks together, so there is a time to go from
// the first card. Kept on the watch as it is here (KEEP_PACE): a change of layout would misread an older one.
#define PACE_COUNT 8
#define ALL_DECKS 0      // the first one, with the key 0
#define SLOWEST_S 120    // a card that took longer counts as this, so a pause doesn't skew the pace
#define WEIGHT_OF_PAST 10
#define FEWEST_CARDS 3   // before a pace is worth showing
#define BIG_JUMP 5       // cards at once: a bury or another deck, not reviews
#define SAVE_EVERY 10    // cards, so that a crash loses little

typedef struct {
  uint32_t key;     // the deck
  uint16_t tenths;  // seconds per card x 10
  uint16_t cards;
} Pace;

static Pace s_paces[PACE_COUNT];
static int s_cards_done;            // this session, going by the counts
static int s_last_total = -1;       // -1 = none yet
static time_t s_last_card_at;       // when the total last went down (or was first seen)

void pace_load(void) {
  if (persist_exists(KEEP_PACE)) persist_read_data(KEEP_PACE, s_paces, sizeof(s_paces));
}

void pace_save(void) { persist_write_data(KEEP_PACE, s_paces, sizeof(s_paces)); }

void pace_pretend(int seconds_per_card) {
  s_paces[ALL_DECKS] = (Pace) { .key = 0, .tenths = seconds_per_card * 10, .cards = 9 };
}

static uint32_t deck_key(void) {
  uint32_t hash = 5381;  // djb2
  for (const char *p = card.deck; *p; p++) {
    if (p[0] == ' ' && (unsigned char)p[1] == 0xC2) break;  // stop at " · question"
    hash = hash * 33 + (unsigned char)*p;
  }
  return hash ? hash : 1;  // 0 is for all decks
}

static Pace *find_pace(uint32_t key) {
  for (int i = ALL_DECKS + 1; i < PACE_COUNT; i++) if (s_paces[i].key == key && s_paces[i].cards) return &s_paces[i];
  return NULL;
}

static Pace *find_or_add_pace(uint32_t key) {
  Pace *found = find_pace(key);
  if (found) return found;
  Pace *least_used = &s_paces[ALL_DECKS + 1];
  for (int i = ALL_DECKS + 2; i < PACE_COUNT; i++) if (s_paces[i].cards < least_used->cards) least_used = &s_paces[i];
  *least_used = (Pace) { .key = key };
  return least_used;
}

// A plain average at first, then the last ten or so weigh most.
static void add_card(Pace *pace, int seconds) {
  if (seconds > SLOWEST_S) seconds = SLOWEST_S;
  if (seconds < 1) seconds = 1;
  int weight = pace->cards < WEIGHT_OF_PAST ? pace->cards + 1 : WEIGHT_OF_PAST;
  pace->tenths = (uint16_t)((pace->tenths * (weight - 1) + seconds * 10) / weight);
  if (pace->cards < 60000) pace->cards++;
}

static int seconds_per_card(void) {
  Pace *deck = card.deck[0] ? find_pace(deck_key()) : NULL;
  if (deck && deck->cards >= FEWEST_CARDS) return (deck->tenths + 5) / 10;
  if (s_paces[ALL_DECKS].cards >= FEWEST_CARDS) return (s_paces[ALL_DECKS].tenths + 5) / 10;
  int session_seconds = (int)(time(NULL) - app.session_start);
  if (s_cards_done >= FEWEST_CARDS && session_seconds > 0) return session_seconds / s_cards_done;
  return 0;
}

void pace_other_deck(void) { s_last_total = -1; }

void pace_cards_left(int total) {
  time_t now = time(NULL);
  bool first = s_last_total < 0 || total > s_last_total + BIG_JUMP;
  int done = first ? 0 : s_last_total - total;
  s_last_total = total;
  if (first || done > BIG_JUMP) { s_last_card_at = now; return; }
  if (done <= 0) return;  // the same or more: an undo, or a card due again
  int seconds_each = (int)(now - s_last_card_at) / done;
  s_last_card_at = now;
  s_cards_done += done;
  for (int i = 0; i < done; i++) {
    add_card(&s_paces[ALL_DECKS], seconds_each);
    if (card.deck[0]) add_card(find_or_add_pace(deck_key()), seconds_each);
  }
  if (s_paces[ALL_DECKS].cards % SAVE_EVERY < done) pace_save();
}

int minutes_to_go(void) {
  int seconds = seconds_per_card();
  if (!app.cards_left_known || seconds <= 0) return -1;
  int minutes = ((app.cards_left[0] + app.cards_left[1] + app.cards_left[2]) * seconds + 59) / 60;
  return minutes > 999 ? 999 : minutes;
}
