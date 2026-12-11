#pragma once

#include <stdint.h>

constexpr int SC55_LCD_WIDTH = 741;
constexpr int SC55_LCD_HEIGHT = 268;

int SC55_Open(bool mk1, bool sc155, bool st, const char *const *paths, const uint8_t *background);
void SC55_Close();
void SC55_Render(short *samples, int size);
bool SC55_PostMidi(const uint8_t *bytes, uint32_t length);
void SC55_ResetLCD(const uint8_t *background);
void SC55_Display(uint32_t *pixels);
