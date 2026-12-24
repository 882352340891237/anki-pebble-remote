// Everything on the screen.
#include "app.h"

// The colours of AnkiDroid's own buttons.
static GColor label_color(const char *l) {
#ifdef PBL_COLOR
  if (label_is(l, "Again")) return GColorSunsetOrange;
  if (label_is(l, "Hard")) return GColorChromeYellow;
  if (label_is(l, "Good")) return GColorGreen;
  if (label_is(l, "Easy")) return GColorPictonBlue;
  if (label_is(l, "Undo")) return GColorLightGray;
#endif
  return GColorWhite;
}

typedef struct { const char *text, *brief; } Wording;  // brief: for screens where text doesn't fit

static Wording status_wording(void) {
  switch (app.status) {
    case ST_NOT_ANKIDROID: return (Wording){ "Open AnkiDroid reviews", "Open AnkiDroid" };
    case ST_NOT_FOUND:
      if (app.last_sent >= 0 && app.last_sent < N_INPUTS && label_is(app.labels[app.last_sent], "Show card"))
        return (Wording){ "No card to show. Check card access", "No card to show" };
      return (Wording){ "Button not on screen", "No such button" };
    case ST_TAP_OFF: return (Wording){ "Turn on tap mode on phone", "Tap mode is off" };
    case ST_LOCKED: return (Wording){ "Can't do that while locked", "Not while locked" };
    case ST_UNLOCK: return (Wording){ "Unlock the phone to start", "Unlock the phone" };
    case ST_NO_DECK:
      return app.deck_count ? (Wording){ "Couldn't open that deck", "Deck didn't open" }
                            : (Wording){ "Can't read your decks", "No decks found" };
    case ST_NONE_DUE: return (Wording){ "No cards due", "No cards due" };
    case ST_NO_UNDO: return (Wording){ "Nothing to undo", "Nothing to undo" };
    case ST_NO_ANSWER: return (Wording){ "Phone didn't take it", "No answer" };
    case ST_NO_HELPER: return (Wording){ "Can't reach phone helper", "No phone helper" };
    default: return (Wording){ "Waiting for phone...", "Waiting..." };
  }
}

static GSize text_size(const char *text, GFont font, int w) {
  if (!text[0]) return GSize(0, 0);
  return graphics_text_layout_get_content_size(text, font, GRect(0, 0, w, 2000), GTextOverflowModeWordWrap, GTextAlignmentLeft);
}

static const char *that_fits(Wording t, GFont f, int w) {
  return text_size(t.text, f, 1000).w <= w ? t.text : t.brief;
}

static void draw_label(GContext *ctx, GRect box, const char *text, GFont font, GTextAlignment align,
                       bool hot, bool fail) {
  if (!text[0]) return;
  GColor c = label_color(text);
  if (hot) {
    GSize sz = graphics_text_layout_get_content_size(text, font, box, GTextOverflowModeFill, align);
    int x = align == GTextAlignmentRight ? box.origin.x + box.size.w - sz.w - 4
          : align == GTextAlignmentCenter ? box.origin.x + (box.size.w - sz.w) / 2 - 4
          : box.origin.x - 4;
    GRect hl = GRect(x, box.origin.y + 3, sz.w + 8, sz.h + 4);
    graphics_context_set_fill_color(ctx, fail ? PBL_IF_COLOR_ELSE(GColorRed, GColorWhite) : c);
    graphics_fill_rect(ctx, hl, 4, GCornersAll);
    graphics_context_set_text_color(ctx, GColorBlack);
  } else {
    graphics_context_set_text_color(ctx, c);
  }
  graphics_draw_text(ctx, text, font, box, GTextOverflowModeFill, align, NULL);
}

static void draw_triangle(GContext *ctx, GPoint c, int dir) {
  // dir: 0 left, 1 right, 2 up, 3 down
  GPoint p[3];
  int s = 4;
  if (dir == 0) { p[0] = GPoint(c.x - s, c.y); p[1] = GPoint(c.x + s, c.y - s); p[2] = GPoint(c.x + s, c.y + s); }
  else if (dir == 1) { p[0] = GPoint(c.x + s, c.y); p[1] = GPoint(c.x - s, c.y - s); p[2] = GPoint(c.x - s, c.y + s); }
  else if (dir == 2) { p[0] = GPoint(c.x, c.y - s); p[1] = GPoint(c.x - s, c.y + s); p[2] = GPoint(c.x + s, c.y + s); }
  else { p[0] = GPoint(c.x, c.y + s); p[1] = GPoint(c.x - s, c.y - s); p[2] = GPoint(c.x + s, c.y - s); }
  GPathInfo info = { .num_points = 3, .points = p };
  GPath *path = gpath_create(&info);
  graphics_context_set_fill_color(ctx, GColorLightGray);
  gpath_draw_filled(ctx, path);
  gpath_destroy(path);
}

// The time without " AM" / " PM", so the digits stay big.
static const char *clock_text(void) {
  static char clock[8];
  clock_copy_time_string(clock, sizeof(clock));
  char *space = strchr(clock, ' ');
  if (space) *space = '\0';
  return clock;
}

// Big clock, top left, so the watch still tells the time while the remote is open.
static void draw_big_clock(GContext *ctx, int w, bool big) {
  graphics_context_set_text_color(ctx, GColorWhite);
  graphics_draw_text(ctx, clock_text(), fonts_get_system_font(big ? FONT_KEY_LECO_42_NUMBERS : FONT_KEY_LECO_32_BOLD_NUMBERS),
                     GRect(4, big ? -8 : -6, w - 24, big ? 52 : 40), GTextOverflowModeFill, GTextAlignmentLeft, NULL);
}

// A status that isn't a fault: grey, not red.
static bool status_quiet(void) { return app.status == ST_READY || app.status == ST_WAITING || app.status == ST_NO_UNDO; }

// What's wrong, on one line along the bottom, in place of the swipe legend or the hint.
static void draw_banner(GContext *ctx, int w, int h) {
  GFont f = fonts_get_system_font(FONT_KEY_GOTHIC_14_BOLD);
  const char *t = that_fits(status_wording(), f, w - 24);
  GSize ts = text_size(t, f, 1000);
  int pad = 8, bh = 22, bw = ts.w + 2 * pad;
  if (bw > w - 8) bw = w - 8;
  GRect r = GRect((w - bw) / 2, h - bh - 5, bw, bh);
  graphics_context_set_fill_color(ctx, status_quiet()
      ? PBL_IF_COLOR_ELSE(GColorDarkGray, GColorWhite) : PBL_IF_COLOR_ELSE(GColorDarkCandyAppleRed, GColorWhite));
  graphics_fill_rect(ctx, r, bh / 2, GCornersAll);
  graphics_context_set_text_color(ctx, PBL_IF_COLOR_ELSE(GColorWhite, GColorBlack));
  // Gothic 14 bold sits 3 px low in its box: lift it so the gaps above and below match.
  graphics_draw_text(ctx, t, f, GRect(r.origin.x + pad, r.origin.y + 1, bw - 2 * pad, bh), GTextOverflowModeTrailingEllipsis,
                     GTextAlignmentCenter, NULL);
}

static int left_counts_width(GFont f, int gap) {
  int total = 2 * gap;
  for (int i = 0; i < 3; i++) {
    char num[8];
    snprintf(num, sizeof(num), "%d", app.left[i]);
    total += text_size(num, f, 200).w;
  }
  return total;
}

// What's left, AnkiDroid style: "12 3 45" in blue, red and green, starting at x = left (or, with
// left < 0, ending at x = -left). Returns the width (0 if unknown, and then draws nothing).
static int draw_left_counts(GContext *ctx, int left, int y, GFont f, int gap) {
  if (!app.left_known) return 0;
#ifdef PBL_COLOR
  static const uint8_t ink[3] = { GColorPictonBlueARGB8, GColorSunsetOrangeARGB8, GColorGreenARGB8 };
#endif
  static char num[3][8];
  int tw[3], total = 2 * gap;
  for (int i = 0; i < 3; i++) {
    snprintf(num[i], sizeof(num[i]), "%d", app.left[i]);
    tw[i] = text_size(num[i], f, 200).w;
    total += tw[i];
  }
  int x = left >= 0 ? left : -left - total;
  for (int i = 0; i < 3; i++) {
    graphics_context_set_text_color(ctx, PBL_IF_COLOR_ELSE((GColor){ .argb = ink[i] }, GColorWhite));
    graphics_draw_text(ctx, num[i], f, GRect(x, y, tw[i] + 4, 40), GTextOverflowModeFill, GTextAlignmentLeft, NULL);
    x += tw[i] + gap;
  }
  return total;
}

// The deck for the top line: the helper sends its full path ("Spanish::Vocab"), shown as
// "Spanish>Vocab". If it's too wide, the outermost parents go first, so the deck's own name
// always shows. Returns a pointer into a static buffer.
static const char *deck_heading(const char *tag, GFont f, int room) {
  static char path[96];
  int n = 0;
  for (const char *p = tag; *p && n < (int)sizeof(path) - 1; p++) {
    if (p[0] == ' ' && (unsigned char)p[1] == 0xC2 && (unsigned char)p[2] == 0xB7) break;  // " · answer" is obvious here
    if (p[0] == ':' && p[1] == ':') { path[n++] = '>'; p++; }
    else path[n++] = *p;
  }
  path[n] = '\0';
  const char *from = path, *next;
  while (text_size(from, f, 1000).w > room && (next = strchr(from, '>'))) from = next + 1;
  return from;
}

// Small clock and a grey note over a line, for the full-screen card and list screens.
static void draw_header(GContext *ctx, int w, const char *tag) {
  graphics_context_set_text_color(ctx, GColorWhite);
  graphics_draw_text(ctx, clock_text(), fonts_get_system_font(FONT_KEY_GOTHIC_18_BOLD), GRect(6, -2, 60, 22),
                     GTextOverflowModeFill, GTextAlignmentLeft, NULL);
  graphics_context_set_text_color(ctx, GColorLightGray);
  graphics_draw_text(ctx, tag, fonts_get_system_font(FONT_KEY_GOTHIC_14), GRect(56, 1, w - 62, 18),
                     GTextOverflowModeTrailingEllipsis, GTextAlignmentRight, NULL);
  graphics_context_set_stroke_color(ctx, LINE_COLOR);
  graphics_draw_line(ctx, GPoint(4, 22), GPoint(w - 5, 22));
}

// A small speaker, 11 x 9, left edge x, top y: with sound waves while reading aloud is on, crossed
// out when it is off.
static void draw_voice(GContext *ctx, int x, int y) {
  bool off = app.display & DISP_MUTED;
  GColor c = off ? GColorLightGray : GColorWhite;
  graphics_context_set_fill_color(ctx, c);
  graphics_context_set_stroke_color(ctx, c);
  graphics_fill_rect(ctx, GRect(x, y + 3, 2, 3), 0, GCornerNone);
  for (int i = 0; i < 4; i++) graphics_draw_line(ctx, GPoint(x + 2 + i, y + 3 - i), GPoint(x + 2 + i, y + 5 + i));
  if (off) {
    graphics_context_set_stroke_color(ctx, PBL_IF_COLOR_ELSE(GColorRed, GColorWhite));
    graphics_draw_line(ctx, GPoint(x + 7, y + 2), GPoint(x + 10, y + 6));
    graphics_draw_line(ctx, GPoint(x + 10, y + 2), GPoint(x + 7, y + 6));
  } else {
    graphics_draw_line(ctx, GPoint(x + 7, y + 3), GPoint(x + 7, y + 5));
    graphics_draw_line(ctx, GPoint(x + 9, y + 1), GPoint(x + 9, y + 7));
  }
}

#define HOW_ARROW 13  // width of the drawn arrow in a hint, with its gaps

// A hint such as "Tap>card   Hold>toggle card ", drawn with a small arrow for each ">", then an
// optional state word in its own colour. x is the left edge, or with x < 0 the hint is centred in w.
// Returns the width.
static int draw_how(GContext *ctx, int x, int y, int w, const char *how, GColor c,
                    const char *state, GColor state_c, bool state_bold) {
  GFont f = fonts_get_system_font(FONT_KEY_GOTHIC_14), fb = fonts_get_system_font(FONT_KEY_GOTHIC_14_BOLD);
  char part[48];
  int total = 0;
  for (int pass = 0; pass < 2; pass++) {
    int cx = pass ? (x >= 0 ? x : (w - total) / 2) : 0;
    const char *p = how;
    while (*p) {
      const char *gt = strchr(p, '>');
      int n = gt ? gt - p : (int)strlen(p);
      if (n > (int)sizeof(part) - 1) n = sizeof(part) - 1;
      memcpy(part, p, n); part[n] = '\0';
      int pw = text_size(part, f, 400).w;
      if (pass) {
        graphics_context_set_text_color(ctx, c);
        graphics_draw_text(ctx, part, f, GRect(cx, y, pw + 2, 18), GTextOverflowModeFill, GTextAlignmentLeft, NULL);
      }
      cx += pw;
      if (!gt) break;
      if (pass) {  // a small arrow pointing right, centred on the x-height
        int ay = y + 10, ax = cx + 3;
        graphics_context_set_stroke_color(ctx, c);
        graphics_draw_line(ctx, GPoint(ax, ay), GPoint(ax + 6, ay));
        graphics_draw_line(ctx, GPoint(ax + 6, ay), GPoint(ax + 3, ay - 3));
        graphics_draw_line(ctx, GPoint(ax + 6, ay), GPoint(ax + 3, ay + 3));
      }
      cx += HOW_ARROW;
      p = gt + 1;
    }
    if (state && state[0]) {
      GFont sf = state_bold ? fb : f;
      int sw = text_size(state, sf, 400).w;
      if (pass) {
        graphics_context_set_text_color(ctx, state_c);
        graphics_draw_text(ctx, state, sf, GRect(cx, y, sw + 2, 18), GTextOverflowModeFill, GTextAlignmentLeft, NULL);
      }
      cx += sw;
    }
    if (!pass) total = cx;
  }
  return total;
}

static void draw_footer(GContext *ctx, int w, int h, const char *how, GColor c) {
  if (!how[0]) return;
  graphics_context_set_stroke_color(ctx, LINE_COLOR);
  graphics_draw_line(ctx, GPoint(4, h - 20), GPoint(w - 5, h - 20));
  draw_how(ctx, -1, h - 19, w, how, c, NULL, c, false);
}

// True if Bitham, the biggest font, has every letter. Beyond plain ASCII it only has some: no ê, ã, ß or Ü,
// for example, which come out tiny. Found by drawing U+00A0 to U+00FF in all three Bitham sizes used here.
static bool bitham_has(const char *t) {
  static const char HAS[] = "¡¢£©«®°»¿ÁÃÇÉÍÑÓÚàáäåçèéìíñòóöùúüý";  // two bytes each
  for (const char *p = t; *p; p++) {
    if (!(*p & 0x80)) continue;
    const char *h = HAS;
    while (*h && !(h[0] == p[0] && h[1] == p[1])) h += 2;
    if (!*h) return false;
    p++;
  }
  return true;
}

// Card text sizes, biggest first: the question bold, the answer the same size in its own colour.
// Bitham lacks many letters, so cards with those start at Gothic 28 (see bitham_has).
// Bitham 30 has no light weight, so at that size both are bold (the answer still in green).
#define CARD_TIERS 5
#define CARD_BITHAM 2  // tiers below this use Bitham

static const char *const CARD_Q_FONTS[CARD_TIERS] = { FONT_KEY_BITHAM_42_BOLD, FONT_KEY_BITHAM_30_BLACK,
                                                      FONT_KEY_GOTHIC_28_BOLD, FONT_KEY_GOTHIC_24_BOLD, FONT_KEY_GOTHIC_18_BOLD };

static const char *const CARD_A_FONTS[CARD_TIERS] = { FONT_KEY_BITHAM_42_LIGHT, FONT_KEY_BITHAM_30_BLACK,
                                                      FONT_KEY_GOTHIC_28, FONT_KEY_GOTHIC_24, FONT_KEY_GOTHIC_18 };

// True if every word fits on a line at this size (no word gets broken in the middle).
static bool words_fit(const char *t, GFont f, int w) {
  char word[48];
  while (*t) {
    while (*t == ' ' || *t == '\n') t++;
    int n = 0;
    while (t[n] && t[n] != ' ' && t[n] != '\n') n++;
    if (!n) break;
    int m = n < (int)sizeof(word) - 1 ? n : (int)sizeof(word) - 1;
    memcpy(word, t, m); word[m] = '\0';
    if (text_size(word, f, 2000).w > w) return false;
    t += n;
  }
  return true;
}

// Bitham 42's p, g and y hang below the height the SDK measures: room for them.
// The smallest text a card may get, from the setting: Gothic 18 (the default), 24 or 28.
static int card_min_tier(void) { return CARD_TIERS - 1 - ((app.display & DISP_TEXT) >> 7); }

static int card_tail(int tier) { return tier == 0 ? 8 : tier == 1 ? 4 : 0; }

// Picks the biggest tier (from first to last) at which question and answer fit in view;
// returns the last one if none does. Fills the fonts and sizes.
static int card_fit(int first, int last, int tw, int view, GFont *fq, GFont *fa, GSize *qs, GSize *as, int *total) {
  if (first < CARD_BITHAM && !(bitham_has(app.card_q) && bitham_has(app.card_a))) first = CARD_BITHAM;
  // Short cards: the biggest Bitham size at which question and answer each stay on one
  // line, so "el paraguas" isn't split over two lines just to be big.
  for (int j = first; j <= last && j < CARD_BITHAM; j++) {
    GFont q = fonts_get_system_font(CARD_Q_FONTS[j]), a = fonts_get_system_font(CARD_A_FONTS[j]);
    if (strchr(app.card_q, '\n') || strchr(app.card_a, '\n')) break;
    if (text_size(app.card_q, q, 2000).w > tw || text_size(app.card_a, a, 2000).w > tw) continue;
    GSize sq = text_size(app.card_q, q, tw), sa = text_size(app.card_a, a, tw);
    sq.h += card_tail(j);
    int t = sq.h + 6 + (app.card_a[0] ? 8 + sa.h + 6 + card_tail(j) : 0);
    if (t > view) continue;
    *fq = q; *fa = a; *qs = sq; *as = sa; *total = t;
    return j;
  }
  int i = first;
  for (; i <= last; i++) {
    *fq = fonts_get_system_font(CARD_Q_FONTS[i]);
    *fa = fonts_get_system_font(CARD_A_FONTS[i]);
    if (i < last && !(words_fit(app.card_q, *fq, tw) && words_fit(app.card_a, *fa, tw))) continue;
    *qs = text_size(app.card_q, *fq, tw);
    *as = text_size(app.card_a, *fa, tw);
    qs->h += card_tail(i);
    *total = qs->h + 6 + (app.card_a[0] ? 8 + as->h + 6 + card_tail(i) : 0);
    if (*total <= view || i == last) break;
  }
  return i;
}

// Where the Up, Select and Down buttons are, as heights on the screen.
static int button_y(int i, int h) { static const int pc[3] = { 26, 50, 73 }; return h * pc[i] / 100; }

// A thin upright U-turn arrow for Undo, pressed against the screen's right edge and centred on
// y, 1 px lines in white: shaped like an "n", the tail rises on the right, bends over, and the left
// leg comes down to an arrowhead (pointing back) that ends below where the tail starts.
static void draw_undo_mark(GContext *ctx, int w, int y) {
  int l = w - 5, r = w - 2, top = y - 7;  // the two sides sit close; the tail stops well above the head
  graphics_context_set_stroke_color(ctx, GColorWhite);
  graphics_draw_line(ctx, GPoint(l + 1, top), GPoint(r - 1, top));     // the bend
  graphics_draw_line(ctx, GPoint(r, top + 1), GPoint(r, y + 3));        // tail, ends a little above the head
  graphics_draw_line(ctx, GPoint(l, top + 1), GPoint(l, y + 8));        // leg down to the head
  graphics_draw_line(ctx, GPoint(l, y + 8), GPoint(l - 2, y + 6));      // arrow head
  graphics_draw_line(ctx, GPoint(l, y + 8), GPoint(l + 2, y + 6));
}

// What each button does while the card shows: a thin coloured line on the edge beside it
// (green Good, red Again, blue Easy, yellow Hard, white Show answer), or a U-turn for Undo.
static void draw_button_marks(GContext *ctx, int w, int h, bool card_sides) {
  for (int i = 0; i < 3; i++) {
    const char *l = app.labels[i];
    if (!l[0]) continue;
    int y = button_y(i, h);
    if (label_is(l, "Undo")) { draw_undo_mark(ctx, w, y); continue; }
    bool show = card_sides && !app.card_a[0] && is_grade(l);  // question side: any grade shows the answer
    GColor c = show ? GColorWhite : label_color(l);
#ifdef PBL_COLOR
    if (!show && gcolor_equal(c, GColorWhite)) c = GColorDarkGray;  // other actions: quiet grey
#endif
    graphics_context_set_fill_color(ctx, app.flash == i ? GColorWhite : c);
    graphics_fill_rect(ctx, GRect(w - 4, y - 13, 4, 26), 2, GCornersLeft);
  }
}

// The card screens' top line: the clock, the deck and the cards left.
static void draw_card_header(GContext *ctx, int w, bool counts) {
  GFont f = fonts_get_system_font(FONT_KEY_GOTHIC_14);
  int cw = counts ? draw_left_counts(ctx, -(w - 6), 1, fonts_get_system_font(FONT_KEY_GOTHIC_14_BOLD), 4) : 0;
  if (cw) cw += 6;
  draw_header(ctx, w - cw, deck_heading(app.card_tag, f, w - 62 - cw));
  graphics_draw_line(ctx, GPoint(4, 22), GPoint(w - 5, 22));  // on under the counts, in draw_header's grey
}

// The card glance, full screen: small clock and deck, question, answer, and how to get back.
static void draw_glance(GContext *ctx, int w, int h) {
  graphics_context_set_fill_color(ctx, GColorBlack);
  graphics_fill_rect(ctx, GRect(0, 0, w, h), 0, GCornerNone);

  // Card text first (it scrolls under the header and footer), then the header and footer on top.
  int top = CARD_TOP, foot = app.touch ? 20 : 0, tw = w - CARD_EDGES, view = h - top - foot;  // the hints are all about touch
  // Short cards get big text: take the biggest size at which the whole card fits without
  // scrolling. Long cards fall back to the smallest, Gothic 24, and scroll.
  GFont f_q = NULL, f_a = NULL;
  GSize qs = GSize(0, 0), as = GSize(0, 0);
  int total = 0;
  int last = card_min_tier() < CARD_TIERS - 2 ? card_min_tier() : CARD_TIERS - 2;  // Gothic 24 at the smallest
  if (!app.picture_h) card_fit(0, last, tw, view, &f_q, &f_a, &qs, &as, &total);  // longer cards scroll
  app.glance_max = total > view ? total - view : 0;
  if (app.glance_y > app.glance_max) app.glance_y = app.glance_max;
  if (app.picture_h) {
    picture_draw(ctx, 6, top + 2);
  } else {
    int y = top - app.glance_y;
    graphics_context_set_text_color(ctx, GColorWhite);
    graphics_draw_text(ctx, app.card_q, f_q, GRect(6, y, tw, qs.h + 6), GTextOverflowModeWordWrap,
                       GTextAlignmentLeft, NULL);
    if (app.card_a[0]) {
      y += qs.h + 8;
      graphics_context_set_stroke_color(ctx, LINE_COLOR);
      graphics_draw_line(ctx, GPoint(4, y), GPoint(tw + 6, y));
      graphics_context_set_text_color(ctx, PBL_IF_COLOR_ELSE(GColorMintGreen, GColorWhite));
      graphics_draw_text(ctx, app.card_a, f_a, GRect(6, y + 2, tw, as.h + 6), GTextOverflowModeWordWrap,
                         GTextAlignmentLeft, NULL);
    }
  }

  graphics_context_set_fill_color(ctx, GColorBlack);
  graphics_fill_rect(ctx, GRect(0, 0, w, top - 1), 0, GCornerNone);
  graphics_fill_rect(ctx, GRect(0, h - foot, w, foot), 0, GCornerNone);
  draw_card_header(ctx, w, app.review_open);
  if (app.review_open) draw_button_marks(ctx, w, h, true);
  bool keep = app.touch && (app.display & DISP_HOLD_KEEP) && app.review_open;
  const char *how = !app.touch ? ""
                  : app.glance_max > 0 ? (keep ? "Slide>more   Hold>toggle card off" : "Slide>more   Tap>back")
                  : keep ? "Tap>back   Hold>toggle card off"
                  : "Tap>back";
  draw_footer(ctx, w, h, how, GColorLightGray);
}

// A status that stops a review from being started, shown on the deck list and the screen before it.
static bool start_problem(void) {
  return app.status == ST_UNLOCK || app.status == ST_NO_DECK || app.status == ST_NONE_DUE || app.status == ST_NO_HELPER
      || app.status == ST_NO_ANSWER || app.status == ST_TAP_OFF;
}

// No review and no deck list yet (asking the phone, starting a deck, or nothing due):
// big clock and what's happening. Any button asks for the deck list again.
static void draw_start(GContext *ctx, int w, int h, bool big) {
  draw_big_clock(ctx, w, big);
  if (app.status == ST_NONE_DUE) {  // not a problem: say so plainly, in the middle
    GFont fb = fonts_get_system_font(big ? FONT_KEY_GOTHIC_28_BOLD : FONT_KEY_GOTHIC_24_BOLD);
    graphics_context_set_text_color(ctx, PBL_IF_COLOR_ELSE(GColorGreen, GColorWhite));
    graphics_draw_text(ctx, "All reviews done", fb, GRect(6, big ? h / 2 - 18 : 38, w - 12, 70),
                       GTextOverflowModeWordWrap, GTextAlignmentCenter, NULL);
    graphics_context_set_text_color(ctx, GColorLightGray);
    graphics_draw_text(ctx, "Nothing is due in any deck", fonts_get_system_font(FONT_KEY_GOTHIC_14),
                       GRect(6, big ? h / 2 + 18 : 66, w - 12, 34), GTextOverflowModeWordWrap, GTextAlignmentCenter, NULL);
    // This session, as AnkiDroid sums up a day: cards, minutes, time per card.
    int ss = (int)(time(NULL) - app.session_start);
    if (app.cards > 0 && ss > 0) {
      static char line1[40], line2[32];
      int mins = ss < 90 ? 1 : (ss + 30) / 60;
      snprintf(line1, sizeof(line1), "%d card%s in %d min", app.cards, app.cards == 1 ? "" : "s", mins);
      snprintf(line2, sizeof(line2), "%d s per card", ss / app.cards);
      int y = h - (big ? 64 : 54);
      graphics_context_set_text_color(ctx, GColorWhite);
      graphics_draw_text(ctx, "This session", fonts_get_system_font(FONT_KEY_GOTHIC_14), GRect(6, y, w - 12, 18),
                         GTextOverflowModeFill, GTextAlignmentCenter, NULL);
      graphics_draw_text(ctx, line1, fonts_get_system_font(FONT_KEY_GOTHIC_18_BOLD), GRect(6, y + 14, w - 12, 22),
                         GTextOverflowModeFill, GTextAlignmentCenter, NULL);
      graphics_context_set_text_color(ctx, GColorLightGray);
      graphics_draw_text(ctx, line2, fonts_get_system_font(FONT_KEY_GOTHIC_14), GRect(6, y + 34, w - 12, 18),
                         GTextOverflowModeFill, GTextAlignmentCenter, NULL);
    }
    return;
  }
  GFont f_small = fonts_get_system_font(FONT_KEY_GOTHIC_14);
  int y = big ? 52 : 40;
  graphics_context_set_text_color(ctx, GColorLightGray);
  graphics_draw_text(ctx, start_problem() ? "No review open" : app.opening[0] ? "Opening..." : "Getting your decks...",
                     f_small, GRect(6, y, w - 12, 18), GTextOverflowModeFill, GTextAlignmentLeft, NULL);
  if (app.opening[0] && !start_problem()) {
    graphics_context_set_text_color(ctx, GColorWhite);
    graphics_draw_text(ctx, app.opening, fonts_get_system_font(big ? FONT_KEY_GOTHIC_28_BOLD : FONT_KEY_GOTHIC_24_BOLD),
                       GRect(6, y + 14, w - 12, big ? 64 : 56), GTextOverflowModeTrailingEllipsis, GTextAlignmentLeft, NULL);
  }
}

// Deck list, a collapsed tree: Up/Down choose, Select opens a parent (and starts it once open)
// or starts a deck, Back closes the open parent. Grey decks can't start now (phone locked and the
// deck isn't read aloud); grey parents still open.
#define GREY_DECK PBL_IF_COLOR_ELSE(GColorDarkGray, GColorWhite)

static bool all_grey(void) {
  for (int i = 0; i < app.deck_count; i++) if (!app.decks[i].grey) return false;
  return app.deck_count > 0;
}

static void draw_decks(GContext *ctx, int w, int h) {
  draw_header(ctx, w - 16, w < 180 ? "Decks" : "Choose a deck");
  draw_voice(ctx, w - 17, 6);
  graphics_context_set_stroke_color(ctx, LINE_COLOR);
  graphics_draw_line(ctx, GPoint(4, 22), GPoint(w - 5, 22));
  int row = 30, rows = (h - 24 - (start_problem() ? 28 : 20)) / row;  // a note needs more room than the hint
  int vis[MAX_DECKS], nv = 0, sel = 0;
  for (int n = 0; n < app.deck_count; n++) {
    if (!deck_shown(n)) continue;
    if (n == app.deck_sel) sel = nv;
    vis[nv++] = n;
  }
  if (sel < app.deck_top) app.deck_top = sel;
  if (sel >= app.deck_top + rows) app.deck_top = sel - rows + 1;
  if (app.deck_top > nv - rows) app.deck_top = nv - rows > 0 ? nv - rows : 0;
  GFont f = fonts_get_system_font(FONT_KEY_GOTHIC_24_BOLD);
  for (int i = 0; i < rows && app.deck_top + i < nv; i++) {
    int n = vis[app.deck_top + i], y = 24 + i * row;
    bool on = n == app.deck_sel;
    if (on) {
      graphics_context_set_fill_color(ctx, app.decks[n].grey ? PBL_IF_COLOR_ELSE(GColorDarkGray, GColorWhite)
                                                          : PBL_IF_COLOR_ELSE(GColorCobaltBlue, GColorWhite));
      graphics_fill_rect(ctx, GRect(2, y + 1, w - 4, row - 2), 4, GCornersAll);
    }
    int x = 6 + 12 * (app.decks[n].depth > 4 ? 4 : app.decks[n].depth);
    GColor ink = on ? PBL_IF_COLOR_ELSE(GColorWhite, GColorBlack) : GColorWhite;
    if (app.decks[n].grey) ink = on ? PBL_IF_COLOR_ELSE(GColorLightGray, GColorBlack) : GREY_DECK;
    if (deck_has_kids(n)) {  // > closed, v open
      int cy = y + row / 2;
      graphics_context_set_stroke_color(ctx, ink);
      graphics_context_set_stroke_width(ctx, 2);
      if (app.decks[n].open) {
        graphics_draw_line(ctx, GPoint(x, cy - 2), GPoint(x + 4, cy + 2));
        graphics_draw_line(ctx, GPoint(x + 4, cy + 2), GPoint(x + 8, cy - 2));
      } else {
        graphics_draw_line(ctx, GPoint(x + 2, cy - 4), GPoint(x + 6, cy));
        graphics_draw_line(ctx, GPoint(x + 6, cy), GPoint(x + 2, cy + 4));
      }
      graphics_context_set_stroke_width(ctx, 1);
    }
    x += 12;
    int right = w - 6;
    if (app.decks[n].due >= 0) {  // cards left, on the right
      static char due[8];
      snprintf(due, sizeof(due), "%d", app.decks[n].due);
      GFont fd = fonts_get_system_font(FONT_KEY_GOTHIC_18);
      int dw = text_size(due, fd, 100).w;
      graphics_context_set_text_color(ctx, on ? ink : app.decks[n].grey ? GREY_DECK : GColorLightGray);
      graphics_draw_text(ctx, due, fd, GRect(w - 8 - dw - 2, y + 3, dw + 4, row), GTextOverflowModeFill,
                         GTextAlignmentRight, NULL);
      right = w - 8 - dw - 8;
    }
    graphics_context_set_text_color(ctx, ink);
    // Black and white watches have no grey that shows: thinner letters there.
    GFont fn = PBL_IF_COLOR_ELSE(f, app.decks[n].grey ? fonts_get_system_font(FONT_KEY_GOTHIC_24) : f);
    graphics_draw_text(ctx, app.decks[n].name, fn, GRect(x, y - 2, right - x, row), GTextOverflowModeTrailingEllipsis,
                       GTextAlignmentLeft, NULL);
  }
  int n = app.deck_sel;
  Wording locked = { all_grey() ? "Phone locked: unlock it to start" : "Unlock the phone to start this", "Unlock the phone" };
  const char *how = !all_grey() && deck_has_kids(n) && !app.decks[n].open ? "Select>open"
                  : app.decks[n].grey ? that_fits(locked, fonts_get_system_font(FONT_KEY_GOTHIC_14), w - 8)
                  : "Select>start";
  // Where to turn reading aloud off or on, where there is room for it.
  static char both[80];
  if (w >= 180 && !app.decks[n].grey) {
    snprintf(both, sizeof(both), "%s   Hold>voice %s", how, (app.display & DISP_MUTED) ? "on" : "off");
    how = both;
  }
  if (!start_problem()) draw_footer(ctx, w, h, how, GColorLightGray);
}

// The card view's bottom line: the time to go on the left (where you look during a review) and
// how to switch the card off on the right, whichever of them there is.
static void draw_card_footer(GContext *ctx, int w, int h) {
  bool hold = app.touch && (app.display & DISP_HOLD_KEEP);
  int m = minutes_to_go();
  if (!hold && m < 0) return;
  graphics_context_set_stroke_color(ctx, LINE_COLOR);
  graphics_draw_line(ctx, GPoint(4, h - 20), GPoint(w - 5, h - 20));
  const char *how = "Hold>toggle card ";
  GColor on = PBL_IF_COLOR_ELSE(GColorGreen, GColorWhite);
  int hw = hold ? draw_how(ctx, 0, -1000, w, how, GColorLightGray, "on", on, true) : 0;  // measured off screen
  bool left = false;
  if (m >= 0) {
    static char t[20];
    GFont f = fonts_get_system_font(FONT_KEY_GOTHIC_14_BOLD);
    int room = hold ? w - 22 - hw : w - 12;
    snprintf(t, sizeof(t), "%d min to go", m);
    if (text_size(t, f, 200).w > room) snprintf(t, sizeof(t), "%d min", m);
    int tw = text_size(t, f, 200).w;
    left = tw <= room;
    if (left) {
      graphics_context_set_text_color(ctx, GColorWhite);
      graphics_draw_text(ctx, t, f, GRect(6, h - 19, tw + 4, 18), GTextOverflowModeFill, GTextAlignmentLeft, NULL);
    }
  }
  if (hold) draw_how(ctx, left ? w - 6 - hw : -1, h - 19, w, how, GColorLightGray, "on", on, true);
}

// The dot for the last press, just right of the small clock.
static void draw_dot(GContext *ctx) {
  if (app.dot < 0 || !app.labels[app.dot][0]) return;
  GColor c = label_color(app.labels[app.dot]);
  if (gcolor_equal(c, GColorWhite)) c = PBL_IF_COLOR_ELSE(GColorLightGray, GColorWhite);
  int x = 6 + text_size(clock_text(), fonts_get_system_font(FONT_KEY_GOTHIC_18_BOLD), 80).w + 9;
  graphics_context_set_fill_color(ctx, c);
  graphics_fill_circle(ctx, GPoint(x, 11), 5);
}

// Review on the watch: the card fills the screen, what the buttons do as marks on the right edge.
// A long card scrolls (slide after a hold, see input.c): the text goes under the header and footer,
// and small grey arrows in the middle say there is more above or below.
static void draw_card_mode(GContext *ctx, int w, int h, bool footer) {
  int tw = w - CARD_EDGES, top = CARD_TOP, view = h - top - CARD_BOTTOM;
  if (app.picture_h) {
    app.card_max = app.card_y = 0;
    picture_draw(ctx, 6, CARD_TOP + 2);
  } else {
    GFont fq = NULL, fa = NULL;
    GSize qs = GSize(0, 0), as = GSize(0, 0);
    int total = 0;
    card_fit(0, card_min_tier(), tw, view, &fq, &fa, &qs, &as, &total);
    app.card_max = total > view ? total - view : 0;
    if (app.card_y > app.card_max) app.card_y = app.card_max;
    int y = top - app.card_y;
    graphics_context_set_text_color(ctx, GColorWhite);
    graphics_draw_text(ctx, app.card_q, fq, GRect(6, y, tw, qs.h + 6), GTextOverflowModeWordWrap, GTextAlignmentLeft, NULL);
    if (app.card_a[0]) {
      y += qs.h + 7;  // clear of the tails of g, p and y
      graphics_context_set_stroke_color(ctx, LINE_COLOR);
      graphics_draw_line(ctx, GPoint(4, y), GPoint(tw + 6, y));
      graphics_context_set_text_color(ctx, PBL_IF_COLOR_ELSE(GColorMintGreen, GColorWhite));
      graphics_draw_text(ctx, app.card_a, fa, GRect(6, y + 2, tw, as.h + 6), GTextOverflowModeWordWrap,
                         GTextAlignmentLeft, NULL);
    }
    graphics_context_set_fill_color(ctx, GColorBlack);  // cover what scrolled out of the text area
    graphics_fill_rect(ctx, GRect(0, 0, w, top - 1), 0, GCornerNone);
    graphics_fill_rect(ctx, GRect(0, top + view, w, h - top - view), 0, GCornerNone);
  }
  draw_card_header(ctx, w, true);
  draw_button_marks(ctx, w, h, true);
  draw_dot(ctx);
  if (footer) draw_card_footer(ctx, w, h);
  // More above or below: a small arrow on the line under the header or over the footer.
  int ax = tw / 2 + 6;
  graphics_context_set_fill_color(ctx, GColorBlack);
  if (app.card_y > 0) {
    graphics_fill_rect(ctx, GRect(ax - 8, CARD_TOP - 6, 16, 9), 0, GCornerNone);
    draw_triangle(ctx, GPoint(ax, CARD_TOP - 2), 2);
  }
  if (app.card_y < app.card_max) {
    graphics_context_set_fill_color(ctx, GColorBlack);
    graphics_fill_rect(ctx, GRect(ax - 8, h - CARD_BOTTOM - 2, 16, 9), 0, GCornerNone);
    draw_triangle(ctx, GPoint(ax, h - CARD_BOTTOM + 2), 3);
  }
}

// Which touch input shows the card, for the hint on the main screen (buttons and swipes already
// show their label), or NULL.
static const char *glance_hint(void) {
  if (((app.display & DISP_CARDS) || app.follow) && app.card_hidden && app.review_open && app.touch) return "Tap>card";
  if (label_is(app.labels[IN_TAP], "Show card")) return "Tap>card";
  if (label_is(app.labels[IN_DOUBLE_TAP], "Show card")) return "2 taps>card";
  if (label_is(app.labels[IN_FLICK], "Show card")) return "Flick>card";
  return NULL;
}

// The note after the keep-showing toggle, over whatever screen is up.
static void draw_toast(GContext *ctx, int w, int h) {
  GFont f = fonts_get_system_font(FONT_KEY_GOTHIC_18_BOLD);
  int bw = w - 40, bh = 28, x = 20, y = h / 2 - bh / 2;
  graphics_context_set_fill_color(ctx, PBL_IF_COLOR_ELSE(GColorDarkGray, GColorWhite));
  graphics_fill_rect(ctx, GRect(x, y, bw, bh), 6, GCornersAll);
  graphics_context_set_text_color(ctx, PBL_IF_COLOR_ELSE(GColorWhite, GColorBlack));
  graphics_draw_text(ctx, app.toast, f, GRect(x + 4, y + 2, bw - 8, bh),
                     GTextOverflowModeTrailingEllipsis, GTextAlignmentCenter, NULL);
}

static void canvas_draw(GContext *ctx, int w, int h) {
  if (app.glance) { draw_glance(ctx, w, h); return; }
  bool big = w >= 180;
  if (app.deck_list) {
    draw_decks(ctx, w, h);
    if (start_problem()) draw_banner(ctx, w, h);
    return;
  }
  if (start_screen()) {
    draw_start(ctx, w, h, big);
    if (start_problem() && app.status != ST_NONE_DUE) draw_banner(ctx, w, h);  // nothing due has its own screen
    return;
  }
  if (card_mode()) {
    bool note = app.status != ST_READY && app.status != ST_WAITING;  // a press that failed must not go unseen
    draw_card_mode(ctx, w, h, !note);
    if (note) draw_banner(ctx, w, h);
    return;
  }
  GFont f_click = fonts_get_system_font(big ? FONT_KEY_GOTHIC_24_BOLD : FONT_KEY_GOTHIC_18_BOLD);
  GFont f_hold = fonts_get_system_font(big ? FONT_KEY_GOTHIC_18 : FONT_KEY_GOTHIC_14);
  GFont f_small = fonts_get_system_font(FONT_KEY_GOTHIC_14);
  GFont f_time = fonts_get_system_font(big ? FONT_KEY_LECO_20_BOLD_NUMBERS : FONT_KEY_GOTHIC_18_BOLD);

  graphics_context_set_fill_color(ctx, GColorBlack);
  graphics_fill_rect(ctx, GRect(0, 0, w, h), 0, GCornerNone);

  draw_big_clock(ctx, w, big);

  // Status: a dot top right, green when all is well, grey while waiting for the phone. A problem also gets a banner along the
  // bottom (drawn last, over the swipe legend), so its text never runs into the labels.
  graphics_context_set_fill_color(ctx, app.status == ST_WAITING ? PBL_IF_COLOR_ELSE(GColorLightGray, GColorWhite)
                                  : status_quiet() ? PBL_IF_COLOR_ELSE(GColorGreen, GColorWhite)
                                                   : PBL_IF_COLOR_ELSE(GColorRed, GColorWhite));
  graphics_fill_circle(ctx, GPoint(w - 8, 8), 4);
  draw_voice(ctx, w - 30, 4);
  const char *hint = glance_hint();
  if (hint) {  // how to see the card, under the status dot, right-aligned
    int hw = draw_how(ctx, 0, -1000, w, hint, GColorLightGray, NULL, GColorLightGray, false);  // measure (off screen)
    // Small screens have no room for it beside the clock: at the bottom then, unless a note is there.
    if (big) draw_how(ctx, w - 6 - hw, 12, w, hint, GColorLightGray, NULL, GColorLightGray, false);
    else if (app.status == ST_READY && !app.touch) draw_how(ctx, -1, h - 19, w, hint, GColorLightGray, NULL, GColorLightGray, false);
  }

  // Button labels: click label above, "hold" label below, lined up with the three buttons.
  int ys[3] = { button_y(0, h), button_y(1, h), button_y(2, h) };
  int col = w * (big ? 54 : 62) / 100;  // right column for labels
  for (int i = 0; i < 3; i++) {
    int ch = big ? 28 : 22;
    GRect click_box = GRect(w - col - 10, ys[i] - ch + 4, col, ch + 4);
    draw_label(ctx, click_box, app.labels[i], f_click, GTextAlignmentRight, app.flash == i, app.flash_fail);
    if (app.labels[3 + i][0]) {
      static char hold[LABEL_LEN + 6];
      snprintf(hold, sizeof(hold), "hold %s", app.labels[3 + i]);
      GRect hold_box = GRect(w - col - 10, ys[i] + 3, col, big ? 22 : 18);
      if (app.flash == 3 + i) {
        draw_label(ctx, hold_box, app.labels[3 + i], f_hold, GTextAlignmentRight, true, app.flash_fail);
      } else {
        graphics_context_set_text_color(ctx, GColorLightGray);
        graphics_draw_text(ctx, hold, f_hold, hold_box, GTextOverflowModeTrailingEllipsis,
                           GTextAlignmentRight, NULL);
      }
    }
  }

  draw_button_marks(ctx, w, h, false);

  // On the left: cards left, time spent this session, and a guess at the time to go (cards left
  // at this session's pace, once a few cards are done; learning cards come back, so it's rough).
  int lw = w / 2 - 8;  // room for "cards left" even on small screens; the right labels start further in
  static char sess_t[12], togo_t[12];
  time_t now = time(NULL);
  int ss = (int)(now - app.session_start);
  if (ss < 0) ss = 0;
  bool live = app.display & DISP_LIVE;
  if (live) snprintf(sess_t, sizeof(sess_t), "%d:%02d", ss / 60 % 1000, ss % 60);
  else snprintf(sess_t, sizeof(sess_t), "%d", ss / 60);
  int m = minutes_to_go();
  bool guess = m >= 0 && (big || app.status == ST_READY);  // on small screens a note takes its place
  if (guess) snprintf(togo_t, sizeof(togo_t), "%d", m);
  int y = h * 22 / 100;
  // What's left in the deck, AnkiDroid's colours; nothing if the phone hasn't said.
  if (app.left_known) {
    // Thousands of cards need smaller numbers to stay clear of the first button's labels.
    static char hold[LABEL_LEN + 6];
    snprintf(hold, sizeof(hold), "hold %s", app.labels[IN_HOLD_UP]);
    int click_w = text_size(app.labels[IN_UP], f_click, w).w, hold_w = app.labels[IN_HOLD_UP][0] ? text_size(hold, f_hold, w).w : 0;
    int room = w - 10 - (click_w > hold_w ? click_w : hold_w) - 6 - 4;
    GFont f_left = fonts_get_system_font(big ? FONT_KEY_LECO_20_BOLD_NUMBERS : FONT_KEY_GOTHIC_18_BOLD);
    int gap = big ? 10 : 7, down = big ? 6 : 4;
    if (big && left_counts_width(f_left, gap) > room) { f_left = fonts_get_system_font(FONT_KEY_GOTHIC_18_BOLD); gap = 7; }
    if (left_counts_width(f_left, gap) > room) { f_left = fonts_get_system_font(FONT_KEY_GOTHIC_14_BOLD); gap = 4; down += 3; }
    draw_left_counts(ctx, 6, y + down, f_left, gap);
    graphics_context_set_text_color(ctx, GColorLightGray);
    graphics_draw_text(ctx, "cards left", f_small, GRect(7, y + (big ? 30 : 22), lw, 16), GTextOverflowModeFill, GTextAlignmentLeft, NULL);
  }
  y = h * 50 / 100 + (big ? 5 : 4);
  graphics_context_set_text_color(ctx, GColorWhite);
  graphics_draw_text(ctx, sess_t, f_time, GRect(6, y, lw, 24), GTextOverflowModeFill, GTextAlignmentLeft, NULL);
  graphics_context_set_text_color(ctx, GColorLightGray);
  graphics_draw_text(ctx, live ? "spent" : "min spent", f_small, GRect(7, y + (big ? 20 : 18), lw, 16), GTextOverflowModeFill, GTextAlignmentLeft, NULL);
  if (guess) {
    y += big ? 42 : 36;
    graphics_context_set_text_color(ctx, GColorWhite);
    graphics_draw_text(ctx, togo_t, f_time, GRect(6, y, lw, 24), GTextOverflowModeFill, GTextAlignmentLeft, NULL);
    graphics_context_set_text_color(ctx, GColorLightGray);
    graphics_draw_text(ctx, "min to go", f_small, GRect(7, y + (big ? 20 : 18), lw, 16), GTextOverflowModeFill, GTextAlignmentLeft, NULL);
  }

  // Swipe legend along the bottom (touch watches only), if swipes do anything; a status pill takes its place.
  bool swipes = app.scroll == SCROLL_SWIPE;
  for (int i = IN_SWIPE_LEFT; i <= IN_SWIPE_DOWN; i++) if (app.labels[i][0]) swipes = true;
  if (app.touch && swipes && app.status == ST_READY) {
    int lh = 18, ly = h - lh - 2, cw = w / 4;
    static const int order[4] = { IN_SWIPE_LEFT, IN_SWIPE_RIGHT, IN_SWIPE_UP, IN_SWIPE_DOWN };
    graphics_context_set_stroke_color(ctx, LINE_COLOR);
    graphics_draw_line(ctx, GPoint(4, ly - 2), GPoint(w - 5, ly - 2));
    for (int i = 0; i < 4; i++) {
      int in = order[i];
      draw_triangle(ctx, GPoint(i * cw + 7, ly + 8), i);
      if (app.flash == in) {
        draw_label(ctx, GRect(i * cw + 13, ly - 2, cw - 13, lh), app.labels[in], f_small,
                   GTextAlignmentLeft, true, app.flash_fail);
      } else {
        graphics_context_set_text_color(ctx, label_color(app.labels[in]));
        const char *txt = app.labels[in][0] ? app.labels[in] : "-";
        if (app.scroll == SCROLL_SWIPE && (in == IN_SWIPE_UP || in == IN_SWIPE_DOWN)) txt = "Scroll";
        graphics_draw_text(ctx, txt, f_small,
                           GRect(i * cw + 13, ly - 2, cw - 13, lh), GTextOverflowModeTrailingEllipsis,
                           GTextAlignmentLeft, NULL);
      }
    }
  }
  if (app.status != ST_READY) draw_banner(ctx, w, h);
}

void canvas_update(Layer *layer, GContext *ctx) {
  GRect b = layer_get_bounds(layer);
  canvas_draw(ctx, b.size.w, b.size.h);
  if (app.toast) draw_toast(ctx, b.size.w, b.size.h);
}
