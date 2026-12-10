#include "controller.h"

#include <string.h>

static cc_bool Controller_GetButtonBit(const Controller_Callback callback, const void *user_data, const cc_u8f controller_index, const Controller_Button button)
{
	return !callback((void*)user_data, controller_index, button);
}

/* Mega Den patch 0001: a global switch between the 6-button pad (default) and the original
   3-button pad. A few games misbehave with a 6-button pad attached (they read the extra
   strobe states as button presses), so the frontend can plug in a 3-button pad instead. */
static cc_bool controller_six_button_enabled = cc_true;

void Controller_SetSixButtonEnabled(const cc_bool enabled)
{
	controller_six_button_enabled = enabled;
}

void Controller_Initialise(Controller* const controller)
{
	memset(controller, 0, sizeof(*controller));
}

cc_u8f Controller_Read(Controller* const controller, const cc_u8f controller_index, const Controller_Callback callback, const void *user_data)
{
	if (controller->th_bit)
	{
		switch (controller->strobes)
		{
			default:
				return (Controller_GetButtonBit(callback, user_data, controller_index, CONTROLLER_BUTTON_C) << 5)
				     | (Controller_GetButtonBit(callback, user_data, controller_index, CONTROLLER_BUTTON_B) << 4)
				     | (Controller_GetButtonBit(callback, user_data, controller_index, CONTROLLER_BUTTON_RIGHT) << 3)
				     | (Controller_GetButtonBit(callback, user_data, controller_index, CONTROLLER_BUTTON_LEFT) << 2)
				     | (Controller_GetButtonBit(callback, user_data, controller_index, CONTROLLER_BUTTON_DOWN) << 1)
				     | (Controller_GetButtonBit(callback, user_data, controller_index, CONTROLLER_BUTTON_UP) << 0);

			case 3:
				return (Controller_GetButtonBit(callback, user_data, controller_index, CONTROLLER_BUTTON_C) << 5)
				     | (Controller_GetButtonBit(callback, user_data, controller_index, CONTROLLER_BUTTON_B) << 4)
				     | (Controller_GetButtonBit(callback, user_data, controller_index, CONTROLLER_BUTTON_MODE) << 3)
				     | (Controller_GetButtonBit(callback, user_data, controller_index, CONTROLLER_BUTTON_X) << 2)
				     | (Controller_GetButtonBit(callback, user_data, controller_index, CONTROLLER_BUTTON_Y) << 1)
				     | (Controller_GetButtonBit(callback, user_data, controller_index, CONTROLLER_BUTTON_Z) << 0);
		}
	}
	else
	{
		switch (controller->strobes)
		{
			default:
				return (Controller_GetButtonBit(callback, user_data, controller_index, CONTROLLER_BUTTON_START) << 5)
				     | (Controller_GetButtonBit(callback, user_data, controller_index, CONTROLLER_BUTTON_A) << 4)
				     | (Controller_GetButtonBit(callback, user_data, controller_index, CONTROLLER_BUTTON_DOWN) << 1)
				     | (Controller_GetButtonBit(callback, user_data, controller_index, CONTROLLER_BUTTON_UP) << 0);

			case 2:
				return (Controller_GetButtonBit(callback, user_data, controller_index, CONTROLLER_BUTTON_START) << 5)
				     | (Controller_GetButtonBit(callback, user_data, controller_index, CONTROLLER_BUTTON_A) << 4);

			case 3:
				return (Controller_GetButtonBit(callback, user_data, controller_index, CONTROLLER_BUTTON_START) << 5)
				     | (Controller_GetButtonBit(callback, user_data, controller_index, CONTROLLER_BUTTON_A) << 4)
				     | 0xF;
		}
	}
}

void Controller_Write(Controller* const controller, const cc_u8f value)
{
	const cc_bool new_th_bit = (value & 0x40) != 0;

	/* TODO: The 1us latch time! Doesn't Decap Attack rely on that? */
	if (new_th_bit && !controller->th_bit && controller_six_button_enabled)
	{
		controller->strobes = (controller->strobes + 1) % 4;
		controller->countdown = 1500; /* 1.5ms */
	}

	controller->th_bit = new_th_bit;
}

void Controller_DoMicroseconds(Controller* const controller, const cc_u16f microseconds)
{
	if (controller->countdown >= microseconds)
	{
		controller->countdown -= microseconds;
	}
	else
	{
		controller->countdown = 0;
		controller->strobes = 0;
	}
}
