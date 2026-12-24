// A stand-in for the Pebble SDK, so that the whole watch app runs on a computer. Only what the app uses.
// fake_pebble.c has the other half: a clock that tests move by hand, and a log of everything the app does.
//
// PBL_COLOR, PBL_DISPLAY_WIDTH and PBL_DISPLAY_HEIGHT come from the compiler's command line (see run.sh).
#pragma once
#include <stdbool.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>

#define time(result) fake_time(result)
time_t fake_time(time_t *result);
uint16_t time_ms(time_t *seconds, uint16_t *milliseconds);

#ifdef PBL_COLOR
#define PBL_IF_COLOR_ELSE(color, other) (color)
#else
#define PBL_IF_COLOR_ELSE(color, other) (other)
#endif

// ---- Shapes and colours
typedef struct { int16_t x, y; } GPoint;
typedef struct { int16_t w, h; } GSize;
typedef struct { GPoint origin; GSize size; } GRect;
#define GPoint(px, py) ((GPoint){ .x = (px), .y = (py) })
#define GSize(width, height) ((GSize){ .w = (width), .h = (height) })
#define GRect(px, py, width, height) ((GRect){ .origin = { .x = (px), .y = (py) }, .size = { .w = (width), .h = (height) } })

typedef union { uint8_t argb; } GColor;
#define COLOR(value) ((GColor){ .argb = (value) })
#define GColorBlack COLOR(0xC0)
#define GColorWhite COLOR(0xFF)
#define GColorLightGray COLOR(0xEA)
#define GColorDarkGray COLOR(0xD5)
#define GColorRed COLOR(0xF0)
#define GColorDarkCandyAppleRed COLOR(0xE0)
#define GColorSunsetOrangeARGB8 0xF5
#define GColorSunsetOrange COLOR(GColorSunsetOrangeARGB8)
#define GColorChromeYellow COLOR(0xF8)
#define GColorGreenARGB8 0xCC
#define GColorGreen COLOR(GColorGreenARGB8)
#define GColorMintGreen COLOR(0xEE)
#define GColorPictonBlueARGB8 0xDB
#define GColorPictonBlue COLOR(GColorPictonBlueARGB8)
#define GColorCobaltBlue COLOR(0xC6)
bool gcolor_equal(GColor a, GColor b);

typedef enum { GCornerNone = 0, GCornersAll = 15, GCornersLeft = 9 } GCornerMask;
typedef enum { GTextOverflowModeWordWrap, GTextOverflowModeTrailingEllipsis, GTextOverflowModeFill } GTextOverflowMode;
typedef enum { GTextAlignmentLeft, GTextAlignmentCenter, GTextAlignmentRight } GTextAlignment;
typedef struct { uint32_t num_points; GPoint *points; } GPathInfo;
typedef struct GPath GPath;
typedef struct GContext GContext;
typedef const struct FakeFont *GFont;

GFont fonts_get_system_font(const char *key);
#define FONT_KEY_GOTHIC_14 "Gothic 14"
#define FONT_KEY_GOTHIC_14_BOLD "Gothic 14 bold"
#define FONT_KEY_GOTHIC_18 "Gothic 18"
#define FONT_KEY_GOTHIC_18_BOLD "Gothic 18 bold"
#define FONT_KEY_GOTHIC_24 "Gothic 24"
#define FONT_KEY_GOTHIC_24_BOLD "Gothic 24 bold"
#define FONT_KEY_GOTHIC_28 "Gothic 28"
#define FONT_KEY_GOTHIC_28_BOLD "Gothic 28 bold"
#define FONT_KEY_BITHAM_30_BLACK "Bitham 30 black"
#define FONT_KEY_BITHAM_42_BOLD "Bitham 42 bold"
#define FONT_KEY_BITHAM_42_LIGHT "Bitham 42 light"
#define FONT_KEY_LECO_20_BOLD_NUMBERS "Leco 20"
#define FONT_KEY_LECO_32_BOLD_NUMBERS "Leco 32"
#define FONT_KEY_LECO_42_NUMBERS "Leco 42"

GSize graphics_text_layout_get_content_size(const char *text, GFont font, GRect box, GTextOverflowMode overflow,
                                            GTextAlignment alignment);
void graphics_draw_text(GContext *ctx, const char *text, GFont font, GRect box, GTextOverflowMode overflow,
                        GTextAlignment alignment, void *attributes);
void graphics_context_set_text_color(GContext *ctx, GColor color);
void graphics_context_set_fill_color(GContext *ctx, GColor color);
void graphics_context_set_stroke_color(GContext *ctx, GColor color);
void graphics_context_set_stroke_width(GContext *ctx, uint8_t width);
void graphics_fill_rect(GContext *ctx, GRect rect, uint16_t radius, GCornerMask corners);
void graphics_fill_circle(GContext *ctx, GPoint center, uint16_t radius);
void graphics_draw_line(GContext *ctx, GPoint from, GPoint to);
GPath *gpath_create(const GPathInfo *info);
void gpath_draw_filled(GContext *ctx, GPath *path);
void gpath_destroy(GPath *path);
void clock_copy_time_string(char *buffer, uint8_t size);

typedef struct GBitmap GBitmap;
typedef enum { GBitmapFormat1Bit, GBitmapFormat1BitPalette } GBitmapFormat;
GBitmap *gbitmap_create_blank(GSize size, GBitmapFormat format);
GBitmap *gbitmap_create_blank_with_palette(GSize size, GBitmapFormat format, GColor *palette, bool free_on_destroy);
void gbitmap_destroy(GBitmap *bitmap);
uint8_t *gbitmap_get_data(const GBitmap *bitmap);
uint16_t gbitmap_get_bytes_per_row(const GBitmap *bitmap);
GRect gbitmap_get_bounds(const GBitmap *bitmap);
void graphics_draw_bitmap_in_rect(GContext *ctx, const GBitmap *bitmap, GRect rect);

// ---- Windows and layers
typedef struct Layer Layer;
typedef struct Window Window;
typedef void (*LayerUpdateProc)(Layer *layer, GContext *ctx);
typedef struct { void (*load)(Window *), (*appear)(Window *), (*disappear)(Window *), (*unload)(Window *); } WindowHandlers;
Layer *layer_create(GRect frame);
void layer_destroy(Layer *layer);
void layer_add_child(Layer *parent, Layer *child);
void layer_mark_dirty(Layer *layer);
void layer_set_update_proc(Layer *layer, LayerUpdateProc update);
GRect layer_get_bounds(const Layer *layer);
Window *window_create(void);
void window_destroy(Window *window);
void window_set_background_color(Window *window, GColor color);
void window_set_window_handlers(Window *window, WindowHandlers handlers);
Layer *window_get_root_layer(const Window *window);
void window_stack_push(Window *window, bool animated);
Window *window_stack_pop(bool animated);
Window *window_stack_get_top_window(void);
void app_event_loop(void);
typedef enum { APP_LAUNCH_USER, APP_LAUNCH_PHONE } AppLaunchReason;
AppLaunchReason launch_reason(void);

// ---- Buttons, touch and wrist
typedef enum { BUTTON_ID_BACK, BUTTON_ID_UP, BUTTON_ID_SELECT, BUTTON_ID_DOWN, NUM_BUTTONS } ButtonId;
typedef void *ClickRecognizerRef;
typedef void (*ClickHandler)(ClickRecognizerRef recognizer, void *context);
typedef void (*ClickConfigProvider)(void *context);
void window_set_click_config_provider(Window *window, ClickConfigProvider provider);
void window_single_click_subscribe(ButtonId button, ClickHandler handler);
void window_long_click_subscribe(ButtonId button, uint16_t delay_ms, ClickHandler down, ClickHandler up);
typedef enum { TouchEvent_Touchdown, TouchEvent_PositionUpdate, TouchEvent_Liftoff } TouchEventType;
typedef struct { TouchEventType type; int16_t x, y; } TouchEvent;
typedef void (*TouchServiceHandler)(const TouchEvent *event, void *context);
bool touch_service_is_enabled(void);
void touch_service_subscribe(TouchServiceHandler handler, void *context);
void touch_service_unsubscribe(void);
typedef enum { ACCEL_AXIS_X, ACCEL_AXIS_Y, ACCEL_AXIS_Z } AccelAxisType;
typedef void (*AccelTapHandler)(AccelAxisType axis, int32_t direction);
void accel_tap_service_subscribe(AccelTapHandler handler);
void accel_tap_service_unsubscribe(void);

// ---- Light, buzz and timers
void light_enable(bool on);
void light_enable_interaction(void);
typedef struct { const uint32_t *durations; uint32_t num_segments; } VibePattern;
void vibes_enqueue_custom_pattern(VibePattern pattern);
void vibes_short_pulse(void);
typedef struct AppTimer AppTimer;
typedef void (*AppTimerCallback)(void *data);
AppTimer *app_timer_register(uint32_t delay_ms, AppTimerCallback callback, void *data);
bool app_timer_reschedule(AppTimer *timer, uint32_t delay_ms);
void app_timer_cancel(AppTimer *timer);
typedef enum { SECOND_UNIT = 1, MINUTE_UNIT = 2 } TimeUnits;
typedef void (*TickHandler)(struct tm *now, TimeUnits changed);
void tick_timer_service_subscribe(TimeUnits units, TickHandler handler);
void tick_timer_service_unsubscribe(void);

// ---- Messages with the phone
typedef enum { TUPLE_BYTE_ARRAY, TUPLE_CSTRING, TUPLE_UINT, TUPLE_INT } TupleType;
typedef union { char cstring[1100]; uint8_t data[1100]; int32_t int32; } TupleValue;
typedef struct { uint32_t key; TupleType type; uint16_t length; TupleValue value[1]; } Tuple;
typedef struct { Tuple tuples[24]; int count; } DictionaryIterator;
typedef enum { APP_MSG_OK, APP_MSG_BUSY, APP_MSG_SEND_TIMEOUT } AppMessageResult;
typedef void (*AppMessageInboxReceived)(DictionaryIterator *message, void *context);
typedef void (*AppMessageOutboxSent)(DictionaryIterator *message, void *context);
typedef void (*AppMessageOutboxFailed)(DictionaryIterator *message, AppMessageResult reason, void *context);
void app_message_register_inbox_received(AppMessageInboxReceived handler);
void app_message_register_outbox_sent(AppMessageOutboxSent handler);
void app_message_register_outbox_failed(AppMessageOutboxFailed handler);
AppMessageResult app_message_open(uint32_t inbox_size, uint32_t outbox_size);
AppMessageResult app_message_outbox_begin(DictionaryIterator **message);
AppMessageResult app_message_outbox_send(void);
void dict_write_int32(DictionaryIterator *message, uint32_t key, int32_t value);
void dict_write_cstring(DictionaryIterator *message, uint32_t key, const char *value);
Tuple *dict_find(const DictionaryIterator *message, uint32_t key);
#include "message_keys.auto.h"  // made from watchapp/package.json by run.sh

// ---- What the watch keeps
bool persist_exists(uint32_t key);
int32_t persist_read_int(uint32_t key);
bool persist_read_bool(uint32_t key);
int persist_read_string(uint32_t key, char *buffer, size_t size);
int persist_read_data(uint32_t key, void *buffer, size_t size);
int persist_write_int(uint32_t key, int32_t value);
int persist_write_bool(uint32_t key, bool value);
int persist_write_string(uint32_t key, const char *value);
int persist_write_data(uint32_t key, const void *data, size_t size);
