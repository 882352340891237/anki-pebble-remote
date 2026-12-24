#include "screen.h"
#include "card.h"
#include "decks.h"
#include "draw.h"
#include "draw_card.h"
#include "draw_decks.h"
#include "draw_remote.h"
#include "draw_status.h"
#include "feedback.h"

// Over whatever screen is up.
static void draw_note(GContext *ctx, int w, int h) {
  const int height = 28, margin = 20;
  GRect box = GRect(margin, h / 2 - height / 2, w - 2 * margin, height);
  graphics_context_set_fill_color(ctx, PBL_IF_COLOR_ELSE(GColorDarkGray, GColorWhite));
  graphics_fill_rect(ctx, box, 6, GCornersAll);
  graphics_context_set_text_color(ctx, PBL_IF_COLOR_ELSE(GColorWhite, GColorBlack));
  graphics_draw_text(ctx, feedback.note, fonts_get_system_font(FONT_KEY_GOTHIC_18_BOLD),
                     GRect(box.origin.x + 4, box.origin.y + 2, box.size.w - 8, height),
                     GTextOverflowModeTrailingEllipsis, GTextAlignmentCenter, NULL);
}

void draw_screen(Layer *layer, GContext *ctx) {
  GSize size = layer_get_bounds(layer).size;
  int w = size.w, h = size.h;
  bool banner;
  if (card.glance) {
    draw_glance(ctx, w, h);
    banner = false;
  } else if (deck_list.showing) {
    draw_decks(ctx, w, h);
    banner = is_start_problem();
  } else if (no_review()) {
    draw_no_review(ctx, w, h);
    banner = is_start_problem() && app.status != STATUS_NOTHING_DUE;  // that has its own screen
  } else if (card_view_shows()) {
    banner = app.status != STATUS_READY && app.status != STATUS_WAITING;  // a press that failed must not go unseen
    draw_card_view(ctx, w, h, !banner);
  } else {
    draw_remote(ctx, w, h);
    banner = app.status != STATUS_READY;
  }
  if (banner) draw_banner(ctx, w, h);
  if (feedback.note) draw_note(ctx, w, h);
}
