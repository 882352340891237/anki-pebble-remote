// Runs the whole watch app through made-up reviews, and writes down what it draws, sends, buzzes and keeps.
// run.sh compares the result with expected/<platform>.txt: a difference is a change in behaviour.
//
// Each scenario runs in its own process (the app's state starts afresh), as: watch_test <scenario name>
#include "fake_pebble.h"

// Inputs and codes as numbers, on purpose: they are the agreement with the phone app, which is
// installed separately, so a renumbering must show up here.
enum { UP = 0, DECKS = 16, FOLLOW_ON = 17 };
enum { READY = 0, NOT_ANKIDROID = 4, NOT_FOUND = 5, TAP_OFF = 6, LOCKED = 7, NO_UNDO = 8, UNLOCK = 9, NO_DECK = 10, NONE_DUE = 11 };
enum { LIGHT = 1, LIVE = 2, CARDS = 8, HOLD_KEEPS = 16, START_KEEPS = 32, AUTOSCROLL = 64, TEXT_LARGE = 128, TEXT_LARGEST = 256, MUTED = 512 };
enum { VIBES_ALL = 15, SCROLL_OFF = 0, SCROLL_HOLD = 1, SCROLL_SWIPE = 2 };

#define DOT " \xC2\xB7 "
#define TREE "0\tDinosaurs\t42\n1\tJurassic\t30\n2\tVery long names\t7\n1\tCretaceous\t12\n*0\tPotions\t9\n" \
             "g0\tTeapots\t120\ng1\tShort and stout\t1\n0\tCheeses of the world and their many smells\t1234\n0\tKnots\t0"
#define LONG_ANSWER "First you catch the cauldron. Then you ask it nicely, and stir clockwise until the frog stops " \
                    "singing. Add nettles, a left sock and one opinion about cheese. Leave it for three weeks, and " \
                    "never look it in the eye, as it remembers faces and holds a grudge for years."

static void label(int input, const char *text) { phone_text(MESSAGE_KEY_LABEL0 + input, text); }

// The first message of the phone app: all settings, labels and the state of the review.
static void greeting(int display, int scroll, bool review_open) {
  static const char *const LABELS[] = { "Good", "Again", "Undo", "Easy", "Hard", "Voice", "Show card", "Hard", "Easy",
                                        "Good", "Again", "", "Undo" };
  phone_int(MESSAGE_KEY_STATUS, READY);
  for (int i = 0; i < 13; i++) label(i, LABELS[i]);
  phone_int(MESSAGE_KEY_VIBES, VIBES_ALL);
  phone_int(MESSAGE_KEY_VIBE_LEVEL, 2);
  phone_int(MESSAGE_KEY_DISPLAY, display);
  phone_int(MESSAGE_KEY_SCROLL, scroll);
  phone_int(MESSAGE_KEY_REVIEW_OPEN, review_open);
  phone_sends();
  wait_ms(100);
}

static void card(const char *question, const char *answer, const char *tag) {
  phone_text(MESSAGE_KEY_CARD_Q, question);
  phone_text(MESSAGE_KEY_CARD_A, answer);
  phone_text(MESSAGE_KEY_CARD_TAG, tag);
  phone_sends();
}

static void counts(const char *left) { phone_text(MESSAGE_KEY_COUNTS, left); phone_sends(); }
static void status(int code) { phone_int(MESSAGE_KEY_STATUS, code); phone_sends(); }
static void review_open(bool open) { phone_int(MESSAGE_KEY_REVIEW_OPEN, open); phone_sends(); }
static void decks(const char *list) { phone_text(MESSAGE_KEY_DECKS, list); phone_sends(); }

// ---- Screens

static void first_start(void) {
  show_screen("waiting for the phone");
  wait_ms(100);
  phone_answers(false, 50);
  press(BUTTON_ID_UP);
  wait_ms(60);
  show_screen("no phone app");
  wait_ms(1000);
  press(BUTTON_ID_BACK);
}

static void remote_screen(void) {
  greeting(0, SCROLL_HOLD, true);
  counts("12,3,45");
  show_screen("remote");
  hold(BUTTON_ID_UP);
  show_screen("Easy lights up");
  wait_ms(1000);
  swipe(150, 100, 60, 100);
  show_screen("a swipe lights up");
  wait_ms(1000);
  greeting(LIVE | MUTED, SCROLL_SWIPE, true);
  counts("1234,567,8901");
  show_screen("seconds, voice off, big counts, swipes scroll");
  wait_ms(3000);
  label(6, ""); label(7, ""); label(8, ""); label(9, ""); label(10, ""); label(12, "Show card"); label(2, "Bury card");
  label(3, "Suspend card");
  phone_sends();
  counts("");
  show_screen("double tap shows the card, no counts");
  label(12, ""); label(11, "Show card"); label(3, "");
  phone_sends();
  show_screen("a flick shows the card");
  flick();
  wait_ms(100);
}

static void problems(void) {
  static const int CODES[] = { NOT_ANKIDROID, NOT_FOUND, TAP_OFF, LOCKED, NO_UNDO, UNLOCK, NO_DECK };
  greeting(0, SCROLL_HOLD, true);
  for (size_t i = 0; i < sizeof(CODES) / sizeof(CODES[0]); i++) {
    status(CODES[i]);
    show_screen("problem on the remote");
  }
  tap(60, 100);  // asks for the card
  wait_ms(500);
  status(NOT_FOUND);
  show_screen("no card to show");
  phone_answers(false, 50);
  press(BUTTON_ID_SELECT);
  wait_ms(60);
  show_screen("the phone didn't take it");
  greeting(CARDS, SCROLL_HOLD, true);
  card("Which cheese has holes?", "", "Cheeses" DOT "question");
  status(NO_UNDO);
  show_screen("problem over the card");
}

static void deck_list(void) {
  greeting(0, SCROLL_HOLD, false);
  show_screen("getting the decks");
  decks(TREE);
  show_screen("decks, closed");
  press(BUTTON_ID_UP);
  show_screen("first deck selected");
  press(BUTTON_ID_SELECT);
  press(BUTTON_ID_DOWN);
  press(BUTTON_ID_SELECT);
  press(BUTTON_ID_DOWN);
  show_screen("two levels open");
  decks(TREE);
  show_screen("a fresh list keeps the selection");
  for (int i = 0; i < 4; i++) press(BUTTON_ID_DOWN);
  show_screen("a deck that can't start now");
  press(BUTTON_ID_SELECT);
  show_screen("... opened");
  press(BUTTON_ID_DOWN);
  press(BUTTON_ID_BACK);
  show_screen("Back closes it");
  press(BUTTON_ID_UP);
  hold(BUTTON_ID_SELECT);
  phone_int(MESSAGE_KEY_DISPLAY, MUTED);
  phone_sends();
  show_screen("voice off");
  wait_ms(2000);
  hold(BUTTON_ID_UP);
  tap(100, 100);
  status(UNLOCK);
  show_screen("unlock the phone");
  press(BUTTON_ID_SELECT);
  wait_ms(100);
  show_screen("opening");
  status(UNLOCK);
  show_screen("it didn't open");
  decks("g0\tTeapots\t120\ng0\tKnots\t3");
  show_screen("everything locked");
  press(BUTTON_ID_BACK);
}

static void starting_a_review(void) {
  greeting(START_KEEPS | HOLD_KEEPS, SCROLL_HOLD, false);
  decks(TREE);
  press(BUTTON_ID_SELECT);
  wait_ms(100);
  phone_int(MESSAGE_KEY_REVIEW_OPEN, 1);
  phone_text(MESSAGE_KEY_COUNTS, "");
  phone_sends();
  wait_ms(100);
  card("Potion for invisible socks?", "", "Potions" DOT "question");
  counts("5,0,4");
  show_screen("the review starts with the card");
  press(BUTTON_ID_BACK);
  show_screen("Back shows the old list at once");
  wait_ms(100);
  press(BUTTON_ID_DOWN);
  decks(TREE);
  show_screen("the new list keeps the choice");
  press(BUTTON_ID_SELECT);
  press(BUTTON_ID_SELECT);
  wait_ms(100);
  phone_int(MESSAGE_KEY_REVIEW_OPEN, 1);
  phone_text(MESSAGE_KEY_COUNTS, "");
  phone_sends();
  wait_ms(100);
  show_screen("another deck, no card yet");
  review_open(false);
  wait_ms(100);
  show_screen("the review ended");
  status(NONE_DUE);
  show_screen("nothing due");
}

static void nothing_due(void) {
  greeting(0, SCROLL_HOLD, true);
  for (int i = 0; i < 6; i++) {
    press(BUTTON_ID_UP);
    wait_ms(20000);
  }
  phone_int(MESSAGE_KEY_REVIEW_OPEN, 0);
  phone_int(MESSAGE_KEY_STATUS, NONE_DUE);
  phone_sends();
  show_screen("nothing due, with this session");
  wait_ms(100);
  press(BUTTON_ID_SELECT);
}

static void glance(void) {
  greeting(0, SCROLL_HOLD, true);
  tap(60, 100);
  wait_ms(500);
  card("Loch", "", "Welsh::Weather::Rain" DOT "question");
  show_screen("glance, one short word");
  wait_ms(9000);
  card("How do you brew a grudge?", LONG_ANSWER, "Potions" DOT "answer");
  show_screen("glance, long answer");
  touch(TouchEvent_Touchdown, 100, 150);
  touch(TouchEvent_PositionUpdate, 100, 90);
  touch(TouchEvent_Liftoff, 100, 90);
  show_screen("... scrolled");
  wait_ms(9999);
  show_screen("still there after 10 seconds without a touch, just");
  wait_ms(2);
  show_screen("gone");
  card("Llyn", "Lake", "Welsh");
  press(BUTTON_ID_UP);
  show_screen("a press closes it and grades");
  wait_ms(300);
  greeting(HOLD_KEEPS, SCROLL_HOLD, true);
  card("Llyn", "Lake", "Welsh");
  touch(TouchEvent_Touchdown, 100, 100);
  wait_ms(500);
  touch(TouchEvent_Liftoff, 100, 100);
  show_screen("a hold keeps it");
  card("Eira", "Snow", "Welsh");
  press(BUTTON_ID_BACK);
}

static void card_view(void) {
  greeting(CARDS | HOLD_KEEPS, SCROLL_HOLD, true);
  counts("12,3,45");
  card("Which dinosaur had 500 teeth?", "", "Dinosaurs::Cretaceous::Very long names of very large lizards" DOT "question");
  show_screen("question");
  press(BUTTON_ID_UP);
  wait_ms(100);
  card("Which dinosaur had 500 teeth?", "Nigersaurus", "Dinosaurs" DOT "answer");
  show_screen("answer, with a dot for the press");
  card("Stra\xC3\x9F" "enbahnhaltestellenschild", "Tram stop sign", "German");
  show_screen("a letter and a word too big for the biggest font");
  card("t\xC3\xA9", "tea", "Teapots");
  show_screen("short");
  card("How do you\nbrew a grudge?", LONG_ANSWER, "Potions" DOT "answer");
  show_screen("long");
  touch(TouchEvent_Touchdown, 100, 150);
  wait_ms(500);
  touch(TouchEvent_PositionUpdate, 100, 90);
  touch(TouchEvent_Liftoff, 100, 90);
  show_screen("... scrolled by hand");
  greeting(CARDS | TEXT_LARGE, SCROLL_SWIPE, true);
  show_screen("bigger smallest text");
  swipe(100, 150, 100, 50);
  show_screen("a swipe turns the page");
  greeting(CARDS | TEXT_LARGEST | AUTOSCROLL | LIGHT, SCROLL_OFF, true);
  card("How do you\nbrew a grudge?", LONG_ANSWER, "Potions" DOT "answer");
  wait_ms(3999);
  show_screen("largest text, before it scrolls by itself");
  wait_ms(2002);
  show_screen("two lines on");
  touch(TouchEvent_Touchdown, 100, 150);
  wait_ms(500);
  touch(TouchEvent_Liftoff, 100, 150);
  wait_ms(60000);
  show_screen("at the end");
}

static void keeping_the_card(void) {
  greeting(HOLD_KEEPS, SCROLL_HOLD, true);
  card("Best knot for a snake?", "None", "Knots");
  wait_ms(11000);
  show_screen("remote after a glance");
  for (int i = 0; i < 2; i++) {
    note("> hold the screen");
    touch(TouchEvent_Touchdown, 100, 120);
    wait_ms(600);
    touch(TouchEvent_Liftoff, 101, 121);
    show_screen("card kept, or not");
    wait_ms(2000);
  }
  greeting(CARDS | HOLD_KEEPS, SCROLL_HOLD, true);
  card("Best knot for a snake?", "None", "Knots");
  note("> hold the screen");
  touch(TouchEvent_Touchdown, 100, 120);
  wait_ms(600);
  touch(TouchEvent_Liftoff, 100, 120);
  wait_ms(2000);
  show_screen("put away, though the setting says always");
  tap(100, 120);
  wait_ms(500);
  show_screen("a tap brings it back");
}

static void pictures(void) {
  uint8_t part[8 + 12] = { 7, 17, 5, 3, 0, 0, 0, 0, 0xFF, 0x00, 0x80, 0x81, 0x18, 0x00, 0xF0, 0x0F, 0x80, 0xAA, 0x55, 0x00 };
  uint8_t rest[8 + 3] = { 7, 17, 5, 3, 12, 0, 0, 0, 0x01, 0x02, 0x80 };
  uint8_t stray[8 + 3] = { 9, 17, 5, 3, 12, 0, 0, 0, 0xFF, 0xFF, 0xFF };
  greeting(CARDS, SCROLL_HOLD, true);
  phone_bytes(MESSAGE_KEY_CARD_PICTURE, part, sizeof(part));
  card("\xD0\xA7\xD0\xB0\xD0\xB9", "Tea", "Teapots");
  phone_bytes(MESSAGE_KEY_CARD_PICTURE, rest, sizeof(rest));
  phone_sends();
  phone_bytes(MESSAGE_KEY_CARD_PICTURE, stray, sizeof(stray));
  phone_sends();
  show_screen("a card in other letters");
  greeting(0, SCROLL_HOLD, true);
  tap(60, 100);
  wait_ms(500);
  phone_bytes(MESSAGE_KEY_CARD_PICTURE, part, sizeof(part));
  card("\xD0\xA7\xD0\xB0\xD0\xB9", "Tea", "Teapots");
  show_screen("... as a glance");
}

static void time_to_go(void) {
  char left[16];
  greeting(CARDS, SCROLL_HOLD, true);
  for (int i = 0; i < 12; i++) {
    card("Is it a teapot?", i % 2 ? "Yes" : "", "Teapots" DOT "question");
    snprintf(left, sizeof(left), "%d,3,45", 20 - i);
    counts(left);
    wait_ms(i == 5 ? 300000 : 7000);  // a break of 5 minutes counts as 2
  }
  show_screen("minutes to go");
  greeting(0, SCROLL_HOLD, true);
  show_screen("... on the remote");
  counts("100,0,0");
  show_screen("another deck");
}

// ---- Presses

static void quick_presses(void) {
  greeting(0, SCROLL_HOLD, true);
  phone_answers(true, 200);
  note("Again must not be replaced by the press after it");
  press(BUTTON_ID_UP); press(BUTTON_ID_SELECT); press(BUTTON_ID_UP);
  wait_ms(2000);
  note("Undo right after a grade undoes that grade");
  press(BUTTON_ID_UP); press(BUTTON_ID_UP); press(BUTTON_ID_DOWN);
  wait_ms(2000);
  note("Back right after a grade keeps the grade, and asks for the decks once");
  press(BUTTON_ID_UP); press(BUTTON_ID_UP); press(BUTTON_ID_BACK); press(BUTTON_ID_BACK);
  wait_ms(2000);
  note("A full queue refuses the newest");
  for (int i = 0; i < 7; i++) press(BUTTON_ID_UP);
  wait_ms(2000);
}

static void counting_cards(void) {
  greeting(0, SCROLL_HOLD, true);
  label(0, "Show answer"); label(1, "Good"); label(2, "Bury card"); label(5, "Undo");
  phone_sends();
  press(BUTTON_ID_UP); wait_ms(1000); press(BUTTON_ID_SELECT); wait_ms(1000);  // one card
  press(BUTTON_ID_UP); wait_ms(1000); press(BUTTON_ID_DOWN); wait_ms(1000);    // buried: doesn't count
  press(BUTTON_ID_SELECT); wait_ms(1000); press(BUTTON_ID_SELECT); wait_ms(1000);  // the second card
  press(BUTTON_ID_SELECT); wait_ms(1000); press(BUTTON_ID_SELECT); wait_ms(1000);  // the third
  hold(BUTTON_ID_DOWN); wait_ms(1000);                                         // undone
}

static void late_presses(void) {
  greeting(0, SCROLL_HOLD, true);
  phone_answers(true, 4000);
  note("A press that waited for seconds is dropped");
  press(BUTTON_ID_UP); press(BUTTON_ID_UP);
  wait_ms(5000);
  note("... with the presses behind it, however new");
  phone_answers(true, 1800);
  press(BUTTON_ID_UP); press(BUTTON_ID_UP);
  wait_ms(1400);
  press(BUTTON_ID_SELECT);
  wait_ms(5000);
  note("After a failure nothing waiting is sent");
  phone_answers(false, 200);
  press(BUTTON_ID_UP); press(BUTTON_ID_SELECT); press(BUTTON_ID_UP);
  wait_ms(5000);
}

static void deck_goes_with_its_name(void) {
  greeting(0, SCROLL_HOLD, false);
  decks(TREE);
  press(BUTTON_ID_SELECT);
  wait_ms(100);
  phone_answers(false, 100);
  status(NO_DECK);
  show_screen("back on the list");
  press(BUTTON_ID_SELECT);
  wait_ms(200);
  show_screen("no answer: back on the list");
}

static void card_stays_on(void) {
  greeting(HOLD_KEEPS, SCROLL_HOLD, true);
  card("Best knot for a snake?", "", "Knots");
  wait_ms(11000);
  touch(TouchEvent_Touchdown, 100, 120);
  wait_ms(600);
  touch(TouchEvent_Liftoff, 100, 120);
  wait_ms(500);
  note("told once; told again when the phone app greets anew");
  greeting(HOLD_KEEPS, SCROLL_HOLD, true);
  wait_ms(500);
}

static void touches(void) {
  greeting(0, SCROLL_HOLD, true);
  tap(100, 120);
  wait_ms(1000);
  note("double tap");
  tap(100, 120); wait_ms(100); tap(100, 120);
  wait_ms(1000);
  label(12, "");
  phone_sends();
  tap(100, 120);  // no double tap to wait for
  minute_passes();
  wait_ms(1000);
  note("the speaker");
  tap(PBL_DISPLAY_WIDTH - 10, 10);
  wait_ms(1000);
  swipe(50, 100, 150, 100); wait_ms(1000);
  swipe(100, 150, 100, 50); wait_ms(1000);
  swipe(100, 50, 100, 150); wait_ms(1000);
  note("too short for a swipe");
  swipe(100, 100, 120, 100); wait_ms(1000);
  note("hold and slide");
  touch(TouchEvent_Touchdown, 100, 150);
  wait_ms(500);
  for (int y = 145; y > 60; y -= 5) { touch(TouchEvent_PositionUpdate, 100, y); wait_ms(20); }
  touch(TouchEvent_Liftoff, 100, 60);
  wait_ms(1000);
  greeting(LIGHT, SCROLL_SWIPE, true);
  swipe(100, 150, 100, 50); wait_ms(1000);
  label(11, "Good");
  phone_sends();
  flick(); wait_ms(1000);
  label(11, "");
  phone_sends();
  flick();
}

// ---- Settings from older versions, and from a review left a moment ago

static void kept_settings(void) {
  show_screen("labels and settings as kept");
  press(BUTTON_ID_UP);
  wait_ms(100);
  show_screen("cards and time carry on");
}

static void keep_old_settings(void) {
  static const char *const LABELS[] = { "Easy", "Good", "Again", "Bury card", "", "Undo", "", "", "", "", "", "", "Show card" };
  struct { uint32_t key; uint16_t tenths, n; } pace[8] = { { 0, 80, 12 } };
  for (int i = 0; i < 13; i++) persist_write_string(i, LABELS[i]);
  persist_write_int(100, 1);
  persist_write_int(101, LIVE | HOLD_KEEPS);
  persist_write_int(102, 0);
  persist_write_int(103, SCROLL_SWIPE);
  persist_write_int(104, time(NULL) - 60);
  persist_write_int(105, 17);
  persist_write_int(106, time(NULL) - 660);
  persist_write_int(107, 1);
  persist_write_bool(108, true);
  persist_write_data(109, pace, sizeof(pace));
}

static const struct { const char *name; void (*run)(void), (*before)(void); } SCENARIOS[] = {
  { "first_start", first_start },
  { "remote_screen", remote_screen },
  { "problems", problems },
  { "deck_list", deck_list },
  { "starting_a_review", starting_a_review },
  { "nothing_due", nothing_due },
  { "glance", glance },
  { "card_view", card_view },
  { "keeping_the_card", keeping_the_card },
  { "pictures", pictures },
  { "time_to_go", time_to_go },
  { "quick_presses", quick_presses },
  { "counting_cards", counting_cards },
  { "late_presses", late_presses },
  { "deck_goes_with_its_name", deck_goes_with_its_name },
  { "card_stays_on", card_stays_on },
  { "touches", touches },
  { "kept_settings", kept_settings, keep_old_settings },
};
#define SCENARIO_COUNT ((int)(sizeof(SCENARIOS) / sizeof(SCENARIOS[0])))
static int s_scenario;

void run_scenario(void) { SCENARIOS[s_scenario].run(); }

int main(int argc, char **argv) {
  for (s_scenario = 0; s_scenario < SCENARIO_COUNT; s_scenario++) {
    if (argc < 2) puts(SCENARIOS[s_scenario].name);
    else if (!strcmp(argv[1], SCENARIOS[s_scenario].name)) {
      note("\n======== %s", argv[1]);
      if (SCENARIOS[s_scenario].before) SCENARIOS[s_scenario].before();
      watch_main();
      return 0;
    }
  }
  return argc > 1;
}
