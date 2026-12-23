// Just enough of the Pebble SDK to run link.c on a computer. See link_test.c.
#pragma once
#include <stdbool.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>
typedef struct { int16_t x, y; } GPoint;
typedef struct { int16_t w, h; } GSize;
typedef struct { GPoint origin; GSize size; } GRect;
typedef struct Layer Layer; typedef struct Window Window; typedef struct GContext GContext; typedef struct AppTimer AppTimer;
typedef enum { TUPLE_BYTE_ARRAY, TUPLE_CSTRING, TUPLE_UINT, TUPLE_INT } TupleType;
typedef union { char cstring[64]; uint8_t data[64]; int32_t int32; } TupleValue;
typedef struct { uint32_t key; TupleType type; uint16_t length; TupleValue value[1]; } Tuple;
typedef struct { Tuple t[24]; int n; } DictionaryIterator;
typedef enum { APP_MSG_OK, APP_MSG_BUSY } AppMessageResult;
typedef struct { const uint32_t *durations; int num_segments; } VibePattern;
typedef void (*AppTimerCallback)(void *);
typedef enum { SECOND_UNIT = 1, MINUTE_UNIT = 2 } TimeUnits;
enum { MESSAGE_KEY_INPUT = 0, MESSAGE_KEY_STATUS = 1, MESSAGE_KEY_VIBES = 3, MESSAGE_KEY_VIBE_LEVEL, MESSAGE_KEY_DISPLAY,
       MESSAGE_KEY_SCROLL, MESSAGE_KEY_CARD_TAG, MESSAGE_KEY_CARD_Q, MESSAGE_KEY_CARD_A, MESSAGE_KEY_LABEL0,
       MESSAGE_KEY_REVIEW_OPEN = 28, MESSAGE_KEY_START_DECK, MESSAGE_KEY_DECKS, MESSAGE_KEY_COUNTS, MESSAGE_KEY_CARD_PICTURE };
void vibes_enqueue_custom_pattern(VibePattern p);
AppTimer *app_timer_register(uint32_t ms, AppTimerCallback f, void *data);
void app_timer_cancel(AppTimer *t);
AppMessageResult app_message_outbox_begin(DictionaryIterator **it);
AppMessageResult app_message_outbox_send(void);
void dict_write_int32(DictionaryIterator *it, uint32_t key, int32_t v);
void dict_write_cstring(DictionaryIterator *it, uint32_t key, const char *s);
Tuple *dict_find(DictionaryIterator *it, uint32_t key);
Layer *window_get_root_layer(Window *w);
Window *window_stack_get_top_window(void);
GRect layer_get_bounds(Layer *l);
void light_enable_interaction(void);
int persist_write_int(uint32_t key, int32_t v);
int persist_write_string(uint32_t key, const char *s);
void tick_timer_service_subscribe(TimeUnits u, void (*f)(struct tm *, TimeUnits));
uint16_t time_ms(time_t *t, uint16_t *ms);
