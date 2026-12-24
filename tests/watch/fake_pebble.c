// The fake watch. Everything the app does with it is printed, so a run is a text that can be compared.
#include "fake_pebble.h"
#include <stdarg.h>

static uint64_t s_now_ms = 1767263400000ULL;  // 10:30 on a Thursday, UTC

void note(const char *format, ...) {
  va_list args;
  va_start(args, format);
  vprintf(format, args);
  va_end(args);
  putchar('\n');
}

// ---- Clock and timers

struct AppTimer { uint64_t due; AppTimerCallback callback; void *data; bool used; };
static AppTimer s_timers[32];
static TickHandler s_tick;

time_t fake_time(time_t *result) {
  time_t now = s_now_ms / 1000;
  if (result) *result = now;
  return now;
}

uint16_t time_ms(time_t *seconds, uint16_t *milliseconds) {
  *seconds = s_now_ms / 1000;
  *milliseconds = s_now_ms % 1000;
  return *milliseconds;
}

AppTimer *app_timer_register(uint32_t delay_ms, AppTimerCallback callback, void *data) {
  for (size_t i = 0; i < sizeof(s_timers) / sizeof(s_timers[0]); i++) {
    if (s_timers[i].used) continue;
    s_timers[i] = (AppTimer){ .due = s_now_ms + delay_ms, .callback = callback, .data = data, .used = true };
    return &s_timers[i];
  }
  abort();
}

bool app_timer_reschedule(AppTimer *timer, uint32_t delay_ms) {
  timer->due = s_now_ms + delay_ms;
  return timer->used;
}

void app_timer_cancel(AppTimer *timer) { timer->used = false; }

static AppTimer *next_timer(void) {
  AppTimer *next = NULL;
  for (size_t i = 0; i < sizeof(s_timers) / sizeof(s_timers[0]); i++) {
    if (s_timers[i].used && (!next || s_timers[i].due < next->due)) next = &s_timers[i];
  }
  return next;
}

void wait_ms(int ms) {
  uint64_t end = s_now_ms + ms;
  for (AppTimer *timer; (timer = next_timer()) && timer->due <= end;) {
    if (timer->due > s_now_ms) s_now_ms = timer->due;
    timer->used = false;
    timer->callback(timer->data);
  }
  s_now_ms = end;
}

void tick_timer_service_subscribe(TimeUnits units, TickHandler handler) {
  s_tick = handler;
  note("ticks every %s", units & SECOND_UNIT ? "second" : "minute");
}
void minute_passes(void) { s_tick(NULL, MINUTE_UNIT); }
void tick_timer_service_unsubscribe(void) { s_tick = NULL; }

// ---- Drawing. Letters have made-up widths: the point is that the same text always gets the same place.

struct FakeFont { const char *name; int width, line; };
static const struct FakeFont s_fonts[] = {
  { FONT_KEY_GOTHIC_14, 5, 14 }, { FONT_KEY_GOTHIC_14_BOLD, 6, 14 }, { FONT_KEY_GOTHIC_18, 7, 18 },
  { FONT_KEY_GOTHIC_18_BOLD, 8, 18 }, { FONT_KEY_GOTHIC_24, 9, 24 }, { FONT_KEY_GOTHIC_24_BOLD, 10, 24 },
  { FONT_KEY_GOTHIC_28, 11, 28 }, { FONT_KEY_GOTHIC_28_BOLD, 12, 28 }, { FONT_KEY_BITHAM_30_BLACK, 18, 30 },
  { FONT_KEY_BITHAM_42_BOLD, 26, 42 }, { FONT_KEY_BITHAM_42_LIGHT, 24, 42 }, { FONT_KEY_LECO_20_BOLD_NUMBERS, 12, 20 },
  { FONT_KEY_LECO_32_BOLD_NUMBERS, 18, 32 }, { FONT_KEY_LECO_42_NUMBERS, 24, 42 },
};
static bool s_drawing;
static uint8_t s_text, s_fill, s_stroke;

GFont fonts_get_system_font(const char *key) {
  for (size_t i = 0; i < sizeof(s_fonts) / sizeof(s_fonts[0]); i++) if (!strcmp(s_fonts[i].name, key)) return &s_fonts[i];
  abort();
}

static int letters(const char *text, int bytes) {
  int count = 0;
  for (int i = 0; i < bytes; i++) if ((text[i] & 0xC0) != 0x80) count++;
  return count;
}

GSize graphics_text_layout_get_content_size(const char *text, GFont font, GRect box, GTextOverflowMode overflow,
                                            GTextAlignment alignment) {
  int per_line = box.size.w / font->width, lines = 1, x = 0, widest = 0;
  if (per_line < 1) per_line = 1;
  for (const char *p = text; *p;) {
    if (*p == '\n') { lines++; x = 0; p++; continue; }
    int bytes = strcspn(p, " \n"), word = letters(p, bytes);
    if (x > 0 && x + word > per_line) { lines++; x = 0; }
    while (word > per_line) { lines++; word -= per_line; widest = per_line; }
    x += word;
    if (x > widest) widest = x;
    p += bytes;
    if (*p == ' ') { x++; p++; }
  }
  return GSize(widest * font->width, lines * font->line);
}

// Something drawn far above the screen is only being measured, and isn't written down.
#define DRAW(...) do { if (s_drawing) note("  " __VA_ARGS__); } while (0)
#define OFF_SCREEN(y) ((y) < -500)
#define RECT_FORMAT "%d,%d %dx%d"
#define RECT(r) (r).origin.x, (r).origin.y, (r).size.w, (r).size.h

bool gcolor_equal(GColor a, GColor b) { return a.argb == b.argb; }
void graphics_context_set_text_color(GContext *ctx, GColor color) { s_text = color.argb; }
void graphics_context_set_fill_color(GContext *ctx, GColor color) { s_fill = color.argb; }
void graphics_context_set_stroke_color(GContext *ctx, GColor color) { s_stroke = color.argb; }
void graphics_context_set_stroke_width(GContext *ctx, uint8_t width) { DRAW("line width %d", width); }

void graphics_draw_text(GContext *ctx, const char *text, GFont font, GRect box, GTextOverflowMode overflow,
                        GTextAlignment alignment, void *attributes) {
  if (OFF_SCREEN(box.origin.y)) return;
  static const char *const PLACES[] = { "left", "center", "right" }, *const ENDS[] = { "wrap", "ellipsis", "fill" };
  char one_line[1100];
  int n = 0;
  for (const char *p = text; *p && n < (int)sizeof(one_line) - 1; p++) one_line[n++] = *p == '\n' ? '|' : *p;
  one_line[n] = '\0';
  DRAW("text " RECT_FORMAT " %s %s, %s, %02X: %s", RECT(box), PLACES[alignment], ENDS[overflow], font->name, s_text, one_line);
}
void graphics_fill_rect(GContext *ctx, GRect rect, uint16_t radius, GCornerMask corners) {
  DRAW("fill " RECT_FORMAT " %02X corners %d/%d", RECT(rect), s_fill, radius, corners);
}
void graphics_fill_circle(GContext *ctx, GPoint center, uint16_t radius) {
  DRAW("circle %d,%d radius %d %02X", center.x, center.y, radius, s_fill);
}
void graphics_draw_line(GContext *ctx, GPoint from, GPoint to) {
  if (OFF_SCREEN(from.y)) return;
  DRAW("line %d,%d %d,%d %02X", from.x, from.y, to.x, to.y, s_stroke);
}

struct GPath { GPoint points[8]; int count; };
GPath *gpath_create(const GPathInfo *info) {
  GPath *path = calloc(1, sizeof(GPath));
  path->count = info->num_points;
  memcpy(path->points, info->points, info->num_points * sizeof(GPoint));
  return path;
}
void gpath_draw_filled(GContext *ctx, GPath *path) {
  char points[80] = "";
  for (int i = 0; i < path->count; i++) sprintf(points + strlen(points), " %d,%d", path->points[i].x, path->points[i].y);
  DRAW("shape%s %02X", points, s_fill);
}
void gpath_destroy(GPath *path) { free(path); }

void clock_copy_time_string(char *buffer, uint8_t size) {
  time_t now = s_now_ms / 1000;
  strftime(buffer, size, "%H:%M", gmtime(&now));
}

struct GBitmap { GSize size; int row; uint8_t ink; uint8_t data[]; };
GBitmap *gbitmap_create_blank(GSize size, GBitmapFormat format) {
  int row = (size.w + 31) / 32 * 4;  // as on the watch, whose rows are whole words long
  GBitmap *bitmap = calloc(1, sizeof(GBitmap) + row * size.h);
  bitmap->size = size;
  bitmap->row = row;
  bitmap->ink = 0xFF;
  return bitmap;
}
GBitmap *gbitmap_create_blank_with_palette(GSize size, GBitmapFormat format, GColor *palette, bool free_on_destroy) {
  GBitmap *bitmap = gbitmap_create_blank(size, format);
  bitmap->ink = palette[1].argb;
  return bitmap;
}
void gbitmap_destroy(GBitmap *bitmap) { free(bitmap); }
uint8_t *gbitmap_get_data(const GBitmap *bitmap) { return (uint8_t *)bitmap->data; }
uint16_t gbitmap_get_bytes_per_row(const GBitmap *bitmap) { return bitmap->row; }
GRect gbitmap_get_bounds(const GBitmap *bitmap) { return (GRect){ .size = bitmap->size }; }
void graphics_draw_bitmap_in_rect(GContext *ctx, const GBitmap *bitmap, GRect rect) {
  DRAW("picture " RECT_FORMAT " %02X", RECT(rect), bitmap->ink);
  if (!s_drawing) return;
  for (int y = 0; y < bitmap->size.h; y++) {
    printf("    ");
    for (int i = 0; i < (bitmap->size.w + 7) / 8; i++) printf("%02X", bitmap->data[y * bitmap->row + i]);
    putchar('\n');
  }
}

// ---- One window with one layer in it

struct Layer { LayerUpdateProc update; };
struct Window { WindowHandlers handlers; Layer root; bool shown; };
static Window s_window;
static Layer s_layer;

Layer *layer_create(GRect frame) { return &s_layer; }
void layer_destroy(Layer *layer) { layer->update = NULL; }
void layer_add_child(Layer *parent, Layer *child) {}
void layer_mark_dirty(Layer *layer) {}
void layer_set_update_proc(Layer *layer, LayerUpdateProc update) { layer->update = update; }
GRect layer_get_bounds(const Layer *layer) { return GRect(0, 0, PBL_DISPLAY_WIDTH, PBL_DISPLAY_HEIGHT); }
Window *window_create(void) { return &s_window; }
void window_destroy(Window *window) {
  if (window->shown) window->handlers.unload(window);
  window->shown = false;
}
void window_set_background_color(Window *window, GColor color) {}
void window_set_window_handlers(Window *window, WindowHandlers handlers) { window->handlers = handlers; }
Layer *window_get_root_layer(const Window *window) { return (Layer *)&window->root; }
Window *window_stack_get_top_window(void) { return s_window.shown ? &s_window : NULL; }
Window *window_stack_pop(bool animated) { note("leaves the app"); return &s_window; }
AppLaunchReason launch_reason(void) { return APP_LAUNCH_USER; }
void app_event_loop(void) { run_scenario(); }

void show_screen(const char *name) {
  note("[%s]", name);
  s_drawing = true;
  static char context;  // never looked into, but a real one is never NULL
  s_layer.update(&s_layer, (GContext *)&context);
  s_drawing = false;
}

// ---- Buttons, touch and wrist

static ClickConfigProvider s_clicks;
static ClickHandler s_click[NUM_BUTTONS], s_hold[NUM_BUTTONS];
static TouchServiceHandler s_touch;
static AccelTapHandler s_flick;

void window_set_click_config_provider(Window *window, ClickConfigProvider provider) { s_clicks = provider; }
void window_single_click_subscribe(ButtonId button, ClickHandler handler) { s_click[button] = handler; }
void window_long_click_subscribe(ButtonId button, uint16_t delay_ms, ClickHandler down, ClickHandler up) { s_hold[button] = down; }
void window_stack_push(Window *window, bool animated) {
  window->shown = true;
  window->handlers.load(window);
  s_clicks(NULL);
}

static const char *const BUTTONS[] = { "Back", "Up", "Select", "Down" };
void press(ButtonId button) { note("> press %s", BUTTONS[button]); s_click[button](NULL, NULL); }
void hold(ButtonId button) { note("> hold %s", BUTTONS[button]); s_hold[button](NULL, NULL); }

#ifdef FAKE_TOUCH
bool touch_service_is_enabled(void) { return true; }
#else
bool touch_service_is_enabled(void) { return false; }
#endif
void touch_service_subscribe(TouchServiceHandler handler, void *context) { s_touch = handler; }
void touch_service_unsubscribe(void) { s_touch = NULL; }
void accel_tap_service_subscribe(AccelTapHandler handler) { s_flick = handler; note("listens for flicks"); }
void accel_tap_service_unsubscribe(void) { s_flick = NULL; note("no longer listens for flicks"); }

void touch(TouchEventType type, int x, int y) {
  if (s_touch) s_touch(&(TouchEvent){ .type = type, .x = x, .y = y }, NULL);
}
void tap(int x, int y) {
  note("> tap %d,%d", x, y);
  touch(TouchEvent_Touchdown, x, y);
  wait_ms(50);
  touch(TouchEvent_Liftoff, x, y);
}
void swipe(int from_x, int from_y, int to_x, int to_y) {
  note("> swipe %d,%d to %d,%d", from_x, from_y, to_x, to_y);
  touch(TouchEvent_Touchdown, from_x, from_y);
  wait_ms(30);
  touch(TouchEvent_PositionUpdate, (from_x + to_x) / 2, (from_y + to_y) / 2);
  wait_ms(30);
  touch(TouchEvent_Liftoff, to_x, to_y);
}
void flick(void) { note("> flick"); if (s_flick) s_flick(ACCEL_AXIS_X, 1); }

void light_enable(bool on) { note("light %s", on ? "on" : "back to the system"); }
void light_enable_interaction(void) { note("light on for a while"); }
void vibes_short_pulse(void) { note("buzz"); }
void vibes_enqueue_custom_pattern(VibePattern pattern) {
  note("buzz %s, %d ms", pattern.num_segments > 1 ? "twice" : "once", (int)pattern.durations[0]);
}

// ---- Messages

static AppMessageInboxReceived s_received;
static AppMessageOutboxSent s_sent;
static AppMessageOutboxFailed s_failed;
static DictionaryIterator s_out, s_in;
static bool s_answers = true;
static int s_answer_ms = 50;

void app_message_register_inbox_received(AppMessageInboxReceived handler) { s_received = handler; }
void app_message_register_outbox_sent(AppMessageOutboxSent handler) { s_sent = handler; }
void app_message_register_outbox_failed(AppMessageOutboxFailed handler) { s_failed = handler; }
AppMessageResult app_message_open(uint32_t inbox_size, uint32_t outbox_size) {
  note("room for messages: %d in, %d out", (int)inbox_size, (int)outbox_size);
  return APP_MSG_OK;
}
AppMessageResult app_message_outbox_begin(DictionaryIterator **message) {
  s_out.count = 0;
  *message = &s_out;
  return APP_MSG_OK;
}

static void answer(void *data) {
  if (s_answers) s_sent(&s_out, NULL);
  else s_failed(&s_out, APP_MSG_SEND_TIMEOUT, NULL);
}
AppMessageResult app_message_outbox_send(void) {
  printf("to the phone:");
  for (int i = 0; i < s_out.count; i++) {
    const Tuple *t = &s_out.tuples[i];
    if (t->type == TUPLE_INT) printf(" %d=%d", (int)t->key, (int)t->value->int32);
    else printf(" %d=\"%s\"", (int)t->key, t->value->cstring);
  }
  putchar('\n');
  app_timer_register(s_answer_ms, answer, NULL);
  return APP_MSG_OK;
}

static Tuple *add_tuple(DictionaryIterator *message, uint32_t key, TupleType type) {
  Tuple *t = &message->tuples[message->count++];
  memset(t, 0, sizeof(*t));
  t->key = key;
  t->type = type;
  return t;
}
void dict_write_int32(DictionaryIterator *message, uint32_t key, int32_t value) {
  Tuple *t = add_tuple(message, key, TUPLE_INT);
  t->value->int32 = value;
  t->length = 4;
}
void dict_write_cstring(DictionaryIterator *message, uint32_t key, const char *value) {
  Tuple *t = add_tuple(message, key, TUPLE_CSTRING);
  strncpy(t->value->cstring, value, sizeof(t->value->cstring) - 1);
  t->length = strlen(value) + 1;
}
Tuple *dict_find(const DictionaryIterator *message, uint32_t key) {
  for (int i = 0; i < message->count; i++) if (message->tuples[i].key == key) return (Tuple *)&message->tuples[i];
  return NULL;
}

void phone_answers(bool yes, int after_ms) { s_answers = yes; s_answer_ms = after_ms; }
void phone_int(uint32_t key, int32_t value) { dict_write_int32(&s_in, key, value); }
void phone_text(uint32_t key, const char *value) { dict_write_cstring(&s_in, key, value); }
void phone_bytes(uint32_t key, const uint8_t *data, int length) {
  Tuple *t = add_tuple(&s_in, key, TUPLE_BYTE_ARRAY);
  memcpy(t->value->data, data, length);
  t->length = length;
}
void phone_sends(void) {
  s_received(&s_in, NULL);
  s_in.count = 0;
}

// ---- What the watch keeps

static struct { bool used; int size; uint8_t data[300]; } s_kept[128];

bool persist_exists(uint32_t key) { return s_kept[key].used; }
int persist_read_data(uint32_t key, void *buffer, size_t size) {
  memcpy(buffer, s_kept[key].data, size);
  return s_kept[key].size;
}
int32_t persist_read_int(uint32_t key) { int32_t value; persist_read_data(key, &value, sizeof(value)); return value; }
bool persist_read_bool(uint32_t key) { return s_kept[key].data[0] != 0; }
int persist_read_string(uint32_t key, char *buffer, size_t size) { return persist_read_data(key, buffer, size); }

static int keep(uint32_t key, const void *data, size_t size) {
  s_kept[key].used = true;
  s_kept[key].size = size;
  memset(s_kept[key].data, 0, sizeof(s_kept[key].data));
  memcpy(s_kept[key].data, data, size);
  return size;
}
int persist_write_data(uint32_t key, const void *data, size_t size) {
  note("keeps %d: %d bytes", (int)key, (int)size);
  return keep(key, data, size);
}
int persist_write_int(uint32_t key, int32_t value) {
  note("keeps %d: %d", (int)key, (int)value);
  return keep(key, &value, sizeof(value));
}
int persist_write_bool(uint32_t key, bool value) {
  note("keeps %d: %s", (int)key, value ? "yes" : "no");
  return keep(key, &value, sizeof(value));
}
int persist_write_string(uint32_t key, const char *value) {
  note("keeps %d: \"%s\"", (int)key, value);
  return keep(key, value, strlen(value) + 1);
}
