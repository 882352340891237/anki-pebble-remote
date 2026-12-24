// Cards in letters that the watch's fonts don't have (Japanese, Russian, Arabic...). The phone draws
// those as a black and white picture, made for the room there is, and sends it in parts.
// See WatchCardText.java on the phone for the format.
#include "app.h"

#define HEADER 8
#define GAP 7  // between question and answer, with a line in it; the same in WatchCardText.java

static GBitmap *s_side[2];  // question, answer
static int s_id = -1;

void picture_clear(void) {
  for (int i = 0; i < 2; i++) {
    if (s_side[i]) gbitmap_destroy(s_side[i]);
    s_side[i] = NULL;
  }
  s_id = -1;
  app.picture_h = 0;
}

static GBitmap *blank(int w, int h, GColor ink) {
  if (h <= 0) return NULL;
#ifdef PBL_COLOR
  static GColor palettes[2][2];
  GColor *p = palettes[gcolor_equal(ink, GColorWhite) ? 0 : 1];
  p[0] = GColorBlack;
  p[1] = ink;
  GBitmap *b = gbitmap_create_blank_with_palette(GSize(w, h), GBitmapFormat1BitPalette, p, false);
#else
  GBitmap *b = gbitmap_create_blank(GSize(w, h), GBitmapFormat1Bit);
#endif
  if (b) memset(gbitmap_get_data(b), 0, gbitmap_get_bytes_per_row(b) * h);
  return b;
}

// One part, in order. The first one starts a new picture.
void picture_part(const uint8_t *d, int n) {
  if (n <= HEADER) return;
  int w = d[1], h = d[2], split = d[3], at = d[4] | d[5] << 8;
  if (at == 0) {
    picture_clear();
    s_side[0] = blank(w, split, GColorWhite);
    s_side[1] = blank(w, h - split, PBL_IF_COLOR_ELSE(GColorMintGreen, GColorWhite));
    s_id = d[0];
    app.picture_h = h + (h > split ? GAP : 0);
  }
  if (d[0] != s_id) return;
  int row = (w + 7) / 8;
  for (int i = HEADER; i < n; i++, at++) {
    int y = at / row, side = y >= split;
    GBitmap *b = s_side[side];
    if (!b || y >= h) return;
    uint8_t v = d[i];
#ifndef PBL_COLOR
    // Black and white watches keep the leftmost dot in the lowest bit.
    v = (v & 0xF0) >> 4 | (v & 0x0F) << 4;
    v = (v & 0xCC) >> 2 | (v & 0x33) << 2;
    v = (v & 0xAA) >> 1 | (v & 0x55) << 1;
#endif
    gbitmap_get_data(b)[(side ? y - split : y) * gbitmap_get_bytes_per_row(b) + at % row] = v;
  }
}

void picture_draw(GContext *ctx, int x, int y) {
  for (int i = 0; i < 2; i++) {
    if (!s_side[i]) continue;
    GSize s = gbitmap_get_bounds(s_side[i]).size;
    if (i == 1) {
      graphics_context_set_stroke_color(ctx, LINE_COLOR);
      graphics_draw_line(ctx, GPoint(4, y + GAP / 2), GPoint(x + s.w, y + GAP / 2));
      y += GAP;
    }
    graphics_draw_bitmap_in_rect(ctx, s_side[i], GRect(x, y, s.w, s.h));
    y += s.h;
  }
}
