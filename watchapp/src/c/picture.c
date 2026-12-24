#include "picture.h"
#include "draw.h"

// Bytes before the dots in each part: a number for the picture, width, height, where the answer starts, where in
// the dots this part goes (two bytes), and how many bytes of dots there are in all (two, not needed here).
#define HEADER 8
#define GAP 7  // between question and answer, with a line in it; the same in WatchCardText.java

enum { QUESTION, ANSWER, SIDE_COUNT };
static GBitmap *s_sides[SIDE_COUNT];
static int s_picture_number = -1;
static bool s_exists;

bool picture_exists(void) { return s_exists; }

void picture_clear(void) {
  for (int i = 0; i < SIDE_COUNT; i++) {
    if (s_sides[i]) gbitmap_destroy(s_sides[i]);
    s_sides[i] = NULL;
  }
  s_picture_number = -1;
  s_exists = false;
}

static GBitmap *create_side(int side, int width, int height) {
  if (height <= 0) return NULL;
#ifdef PBL_COLOR
  static GColor palettes[SIDE_COUNT][2];
  palettes[side][0] = GColorBlack;
  palettes[side][1] = side == ANSWER ? ANSWER_COLOR : GColorWhite;
  GBitmap *bitmap = gbitmap_create_blank_with_palette(GSize(width, height), GBitmapFormat1BitPalette, palettes[side], false);
#else
  GBitmap *bitmap = gbitmap_create_blank(GSize(width, height), GBitmapFormat1Bit);
#endif
  if (bitmap) memset(gbitmap_get_data(bitmap), 0, gbitmap_get_bytes_per_row(bitmap) * height);
  return bitmap;
}

// Black and white watches keep the leftmost dot in the lowest bit, the phone and colour watches in the highest.
static uint8_t watch_order(uint8_t dots) {
#ifndef PBL_COLOR
  dots = (dots & 0xF0) >> 4 | (dots & 0x0F) << 4;
  dots = (dots & 0xCC) >> 2 | (dots & 0x33) << 2;
  dots = (dots & 0xAA) >> 1 | (dots & 0x55) << 1;
#endif
  return dots;
}

// The parts come in order, and the first one starts a new picture.
void picture_receive(const uint8_t *part, int length) {
  if (length <= HEADER) return;
  int number = part[0], width = part[1], height = part[2], answer_y = part[3], at = part[4] | part[5] << 8;
  if (at == 0) {
    picture_clear();
    s_sides[QUESTION] = create_side(QUESTION, width, answer_y);
    s_sides[ANSWER] = create_side(ANSWER, width, height - answer_y);
    s_picture_number = number;
    s_exists = height > 0;
  }
  if (number != s_picture_number) return;
  int row_bytes = (width + 7) / 8;
  if (!row_bytes) return;
  for (int i = HEADER; i < length; i++, at++) {
    int y = at / row_bytes, side = y >= answer_y ? ANSWER : QUESTION;
    GBitmap *bitmap = s_sides[side];
    if (!bitmap || y >= height) return;
    if (side == ANSWER) y -= answer_y;
    gbitmap_get_data(bitmap)[y * gbitmap_get_bytes_per_row(bitmap) + at % row_bytes] = watch_order(part[i]);
  }
}

void picture_draw(GContext *ctx, int x, int y) {
  for (int side = 0; side < SIDE_COUNT; side++) {
    if (!s_sides[side]) continue;
    GSize size = gbitmap_get_bounds(s_sides[side]).size;
    if (side == ANSWER) {
      graphics_context_set_stroke_color(ctx, LINE_COLOR);
      graphics_draw_line(ctx, GPoint(4, y + GAP / 2), GPoint(x + size.w, y + GAP / 2));
      y += GAP;
    }
    graphics_draw_bitmap_in_rect(ctx, s_sides[side], GRect(x, y, size.w, size.h));
    y += size.h;
  }
}
