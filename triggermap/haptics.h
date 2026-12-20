#pragma once

#ifdef __cplusplus
extern "C" {
#endif

// Short buzz from the phone's vibrator. Returns at once: a worker thread makes the HAL
// call, so it can never delay the touch the trigger has just injected.
void trig_haptic_pulse(int ms);

#ifdef __cplusplus
}
#endif
