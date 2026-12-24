// Runs the watch app's link.c with a phone that answers late, to check that no press is lost, swapped or
// sent for the wrong card. Run with: sh tools/test_watch.sh
#include "../../watchapp/src/c/link.c"

App app;
static uint32_t clock_ms = 1000;
static DictionaryIterator out;
static char sent[400];   // what went to the phone, in order: "0 1 ..." and "deck2:Name"
static int fails;        // double buzzes: presses the watch said didn't work

uint16_t time_ms(time_t *t, uint16_t *ms) { *t = clock_ms / 1000; *ms = clock_ms % 1000; return *ms; }
void vibes_enqueue_custom_pattern(VibePattern p) { if (p.num_segments == 3) fails++; }
AppTimer *app_timer_register(uint32_t ms, AppTimerCallback f, void *d) { return NULL; }
void app_timer_cancel(AppTimer *t) {}
AppMessageResult app_message_outbox_begin(DictionaryIterator **it) { out.n = 0; *it = &out; return APP_MSG_OK; }
static Tuple *add(DictionaryIterator *it, uint32_t key, TupleType type) {
  Tuple *t = &it->t[it->n++];
  memset(t, 0, sizeof(*t)); t->key = key; t->type = type;
  return t;
}
void dict_write_int32(DictionaryIterator *it, uint32_t key, int32_t v) { add(it, key, TUPLE_INT)->value->int32 = v; }
void dict_write_cstring(DictionaryIterator *it, uint32_t key, const char *s) {
  Tuple *t = add(it, key, TUPLE_CSTRING);
  strncpy(t->value->cstring, s, 63); t->length = strlen(s) + 1;
}
Tuple *dict_find(DictionaryIterator *it, uint32_t key) {
  for (int i = 0; i < it->n; i++) if (it->t[i].key == key) return &it->t[i];
  return NULL;
}
AppMessageResult app_message_outbox_send(void) {
  Tuple *in = dict_find(&out, MESSAGE_KEY_INPUT), *deck = dict_find(&out, MESSAGE_KEY_START_DECK), *name = dict_find(&out, MESSAGE_KEY_DECKS);
  char *end = sent + strlen(sent);
  if (in) sprintf(end, "%d ", (int)in->value->int32);
  if (deck) sprintf(end, "deck%d:%s ", (int)deck->value->int32, name ? name->value->cstring : "");
  return APP_MSG_OK;
}
Layer *window_get_root_layer(Window *w) { return NULL; }
Window *window_stack_get_top_window(void) { return NULL; }
GRect layer_get_bounds(Layer *l) { return (GRect){ .size = { 200, 228 } }; }
void light_enable_interaction(void) {}
int persist_write_int(uint32_t key, int32_t v) { return 4; }
int persist_write_string(uint32_t key, const char *s) { return 4; }
void tick_timer_service_subscribe(TimeUnits u, void (*f)(struct tm *, TimeUnits)) {}
// The rest of the watch app
void redraw(void) {}
void tick(struct tm *t, TimeUnits u) {}
void glance_keep(void) {}
void autoscroll_start(void) {}
void show_toast(const char *t) { (void)t; }
void apply_inputs(void) {}
void show_decks(const char *t) {}
void picture_part(const uint8_t *d, int n) {}
void picture_clear(void) {}
void left_changed(int t) {}
void pace_reset(void) {}
bool label_is(const char *l, const char *w) { return strncmp(l, w, strlen(w)) == 0; }
bool is_grade(const char *l) { return label_is(l, "Again") || label_is(l, "Good") || label_is(l, "Hard") || label_is(l, "Easy"); }
bool start_screen(void) { return app.heard && (!app.review_open || app.opening[0]) && !app.glance; }

static int bad;
static void check(const char *what, bool ok) { if (!ok) bad++; printf("%s %s   (sent: %s, failed: %d)\n", ok ? "ok  " : "FAIL", what, sent, fails); }
static void ack(uint32_t after) { clock_ms += after; outbox_sent(&out, NULL); }
static void fresh(void) {
  while (s_sending) ack(0);
  memset(&app, 0, sizeof(app));
  app.heard = app.review_open = true; app.vibes = VIBE_FAIL; app.flash = app.dot = app.last_sent = -1;
  strcpy(app.labels[IN_UP], "Good"); strcpy(app.labels[IN_SELECT], "Again"); strcpy(app.labels[IN_DOWN], "Undo");
  s_follow_told = false; sent[0] = '\0'; fails = 0;
}
static void from_phone(int key, int v, int key2, int v2) {
  DictionaryIterator in = { .n = 0 };
  dict_write_int32(&in, key, v); dict_write_int32(&in, key2, v2);
  inbox_received(&in, NULL);
}

int main(void) {
  fresh(); send_input(IN_UP); send_input(IN_SELECT); send_input(IN_UP);
  ack(200); ack(200); ack(200);
  check("show, Again, show: Again isn't replaced", strcmp(sent, "0 1 0 ") == 0 && fails == 0);

  fresh(); send_input(IN_UP); send_input(IN_UP); send_input(IN_DOWN);
  ack(200); ack(200); ack(200);
  check("Undo right after a grade undoes that grade", strcmp(sent, "0 0 2 ") == 0);

  fresh(); send_input(IN_UP); send_input(IN_UP); send_input(IN_DECKS); send_input(IN_DECKS);
  ack(200); ack(200); ack(200);
  check("Back right after a grade keeps the grade", strcmp(sent, "0 0 16 ") == 0);

  fresh(); send_input(IN_UP); send_input(IN_UP);
  ack(4000); 
  check("a press that waited for seconds is dropped, and says so", strcmp(sent, "0 ") == 0 && fails == 1 && !s_sending);

  fresh(); send_input(IN_UP); send_input(IN_UP); clock_ms += 1400; send_input(IN_SELECT);
  ack(400);
  check("... with the presses behind it", strcmp(sent, "0 ") == 0 && fails == 1 && !s_sending);

  fresh(); send_input(IN_UP); send_input(IN_SELECT); send_input(IN_UP);
  outbox_failed(&out, APP_MSG_BUSY, NULL);
  check("after a failure nothing waiting is sent", strcmp(sent, "0 ") == 0 && !s_sending && fails == 1);

  fresh(); for (int i = 0; i < 7; i++) send_input(IN_UP);
  int refused = fails; for (int i = 0; i < 5; i++) ack(100);
  check("a full queue refuses the newest, and says so", refused == 2 && strcmp(sent, "0 0 0 0 0 ") == 0);

  fresh(); send_input(IN_UP); send_input(IN_UP); send_input(IN_SCROLL_DOWN);
  ack(100); ack(100);
  check("a scroll never takes a grade's place", strcmp(sent, "0 0 ") == 0);

  fresh(); strcpy(app.opening, "Music"); send_input(START_DECK_BASE + 2); ack(100);
  check("a picked deck goes with its name", strcmp(sent, "deck2:Music ") == 0);

  fresh(); app.follow = true; follow_sync(); ack(100); follow_sync();
  check("the phone is told once that the card stays on", strcmp(sent, "17 ") == 0);
  from_phone(MESSAGE_KEY_VIBES, 8, MESSAGE_KEY_REVIEW_OPEN, 1);
  check("... and again after it greets the watch anew", strcmp(sent, "17 17 ") == 0);
  return bad != 0;
}
