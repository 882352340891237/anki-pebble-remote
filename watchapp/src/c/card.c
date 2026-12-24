#include "card.h"
#include "decks.h"
#include "feedback.h"
#include "picture.h"
#include "send.h"

#define GLANCE_MS 10000

// After a pause, a line at a time until the end.
#define AUTOSCROLL_WAIT_MS 4000
#define AUTOSCROLL_STEP_MS 2000
#define AUTOSCROLL_STEP_PX 24

Card card;

static AppTimer *s_glance_timer, *s_autoscroll_timer;

bool card_view_on(void) { return ((app.display & DISPLAY_CARDS) || card.kept) && !card.hidden; }

bool card_view_shows(void) {
  return card_view_on() && card.question[0] && !card.glance && app.review_open && !deck_list.opening[0];
}

static void copy_text(char *to, const char *from, size_t size) {
  to[0] = '\0';
  if (from) strncpy(to, from, size - 1);
}

void show_card(const char *question, const char *answer, const char *deck) {
  copy_text(card.question, question, sizeof(card.question));
  copy_text(card.answer, answer, sizeof(card.answer));
  copy_text(card.deck, deck, sizeof(card.deck));
  picture_clear();
  card.glance_scroll.y = card.view_scroll.y = 0;
  autoscroll_start();
  if (!deck_list.showing && !deck_list.opening[0] && !(card_view_on() && app.review_open)) {
    card.glance = true;
    extend_glance();
  }
}

void keep_card(bool on) {
  card.kept = on;
  card.hidden = !on;
  send_card_kept();
  buzz(1);
  show_note(on ? "Card stays on" : "Card stays off");
}

bool card_review_started(void) {
  card.question[0] = '\0';
  picture_clear();
  if (!card.keep_once_open) return false;
  card.kept = true;
  card.hidden = false;
  return true;
}

// ---- The glance

void close_glance(void) {
  if (!card.glance) return;
  card.glance = false;
  if (s_glance_timer) app_timer_cancel(s_glance_timer);
  s_glance_timer = NULL;
  redraw();
}

static void glance_end(void *data) {
  s_glance_timer = NULL;
  close_glance();
}

void extend_glance(void) {
  if (s_glance_timer) app_timer_reschedule(s_glance_timer, GLANCE_MS);
  else s_glance_timer = app_timer_register(GLANCE_MS, glance_end, NULL);
}

// ---- Scrolling

Scroll *card_scroll_state(void) { return card.glance ? &card.glance_scroll : &card.view_scroll; }

void card_scroll(int pixels) {
  Scroll *scroll = card_scroll_state();
  int y = scroll->y + pixels;
  scroll->y = y < 0 ? 0 : y > scroll->max ? scroll->max : y;
  redraw();
}

static void autoscroll_step(void *data) {
  s_autoscroll_timer = NULL;
  Scroll *scroll = card_scroll_state();
  if (!(card.glance || card_view_shows()) || scroll->y >= scroll->max) return;
  card_scroll(AUTOSCROLL_STEP_PX);
  if (card.glance) extend_glance();  // still reading: don't close it under them
  s_autoscroll_timer = app_timer_register(AUTOSCROLL_STEP_MS, autoscroll_step, NULL);
}

void autoscroll_stop(void) {
  if (s_autoscroll_timer) app_timer_cancel(s_autoscroll_timer);
  s_autoscroll_timer = NULL;
}

void autoscroll_start(void) {
  autoscroll_stop();
  if (app.display & DISPLAY_AUTOSCROLL) s_autoscroll_timer = app_timer_register(AUTOSCROLL_WAIT_MS, autoscroll_step, NULL);
}
