#include "draw_status.h"
#include "decks.h"
#include "draw.h"
#include "send.h"

// The brief ones have to fit in 120 px.
static Wording status_wording(void) {
  switch (app.status) {
    case STATUS_NOT_ANKIDROID: return (Wording) { "Open AnkiDroid reviews", "Open AnkiDroid" };
    case STATUS_BUTTON_NOT_FOUND:
      return last_press_was_show_card() ? (Wording) { "No card to show. Check card access", "No card to show" }
                                        : (Wording) { "Button not on screen", "No such button" };
    case STATUS_NO_ACCESS: return (Wording) { "Turn on tap mode on phone", "Tap mode is off" };
    case STATUS_NOT_BY_EAR: return (Wording) { "Can't do that while locked", "Not while locked" };
    case STATUS_LOCKED: return (Wording) { "Unlock the phone to start", "Unlock the phone" };
    case STATUS_NO_DECK:
      return deck_list.count ? (Wording) { "Couldn't open that deck", "Deck didn't open" }
                             : (Wording) { "Can't read your decks", "No decks found" };
    case STATUS_NOTHING_DUE: return (Wording) { "No cards due", "No cards due" };
    case STATUS_NOTHING_TO_UNDO: return (Wording) { "Nothing to undo", "Nothing to undo" };
    case STATUS_NO_ANSWER: return (Wording) { "Phone didn't take it", "No answer" };
    case STATUS_NO_PHONE_APP: return (Wording) { "Can't reach phone helper", "No phone helper" };
    default: return (Wording) { "Waiting for phone...", "Waiting..." };
  }
}

bool is_fault(void) {
  return app.status != STATUS_READY && app.status != STATUS_WAITING && app.status != STATUS_NOTHING_TO_UNDO;
}

bool is_start_problem(void) {
  return app.status == STATUS_LOCKED || app.status == STATUS_NO_DECK || app.status == STATUS_NOTHING_DUE
      || app.status == STATUS_NO_PHONE_APP || app.status == STATUS_NO_ANSWER || app.status == STATUS_NO_ACCESS;
}

void draw_banner(GContext *ctx, int w, int h) {
  const int padding = 8, height = 22;
  GFont font = fonts_get_system_font(FONT_KEY_GOTHIC_14_BOLD);
  const char *text = wording_that_fits(status_wording(), font, w - 24);
  int width = text_width(text, font) + 2 * padding;
  if (width > w - 8) width = w - 8;
  GRect pill = GRect((w - width) / 2, h - height - 5, width, height);
  graphics_context_set_fill_color(ctx, is_fault() ? PBL_IF_COLOR_ELSE(GColorDarkCandyAppleRed, GColorWhite)
                                                  : PBL_IF_COLOR_ELSE(GColorDarkGray, GColorWhite));
  graphics_fill_rect(ctx, pill, height / 2, GCornersAll);
  graphics_context_set_text_color(ctx, PBL_IF_COLOR_ELSE(GColorWhite, GColorBlack));
  // Gothic 14 bold sits 3 px low in its box: lift it so the gaps above and below match.
  graphics_draw_text(ctx, text, font, GRect(pill.origin.x + padding, pill.origin.y + 1, width - 2 * padding, height),
                     GTextOverflowModeTrailingEllipsis, GTextAlignmentCenter, NULL);
}
