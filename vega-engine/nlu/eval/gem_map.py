"""Gem's intent names (Gem_MiniLM_6000_Unique_Evaluation_Sentences.xlsx) -> the Vega NLU action(s) that count as right.

The Vega model predicts the action only (details like on/off or the temperature are filled in by a separate step),
so scoring is at action level: a prediction is right when it is one of the listed actions.
  PRIMARY    the action that does exactly this
  ALSO       a reasonable neighbour (e.g. "is the AC on" asked as a status question or as a power command)
Intents with no equivalent in the Vega scope are listed in UNMAPPED and scored separately (informational).
"""
P = {  # intent: (primary actions, extra acceptable actions)
    "AMBIENT_LIGHT_OFF": ("light.ambient.power",), "AMBIENT_LIGHT_ON": ("light.ambient.power",),
    "APP_OPEN": ("app.open",),
    "ASSISTANT_HELP": ("assistant.control",), "ASSISTANT_IDENTITY": ("assistant.smalltalk",),
    "BRIGHTNESS_DECREASE": ("screen.brightness",), "BRIGHTNESS_INCREASE": ("screen.brightness",), "BRIGHTNESS_SET": ("screen.brightness",),
    "CABIN_LIGHT_OFF": ("light.cabin",), "CABIN_LIGHT_ON": ("light.cabin",),
    "CANCEL_PENDING": ("assistant.control", "msg.followup"),
    "CHARGE_LIMIT_SET": ("ev.charge_limit",),
    "CHARGE_PORT_CLOSE": ("boot.set",), "CHARGE_PORT_OPEN": ("boot.set",),
    "CHARGING_START": ("ev.charge",), "CHARGING_STOP": ("ev.charge",),
    "CONFIRM_NO": ("dialog.answer",), "CONFIRM_YES": ("dialog.answer",),
    "DARK_MODE_OFF": ("display.mode",), "DARK_MODE_ON": ("display.mode",),
    "DOOR_LOCK": ("door.lock",), "DOOR_UNLOCK": ("door.lock",),
    "FOG_LIGHT_OFF": ("light.exterior",), "FOG_LIGHT_ON": ("light.exterior",),
    "FRUNK_CLOSE": ("boot.set",), "FRUNK_OPEN": ("boot.set",),
    "GET_BATTERY_SOC": ("ev.status",), "GET_BATTERY_TEMP": ("ev.status",), "GET_CABIN_TEMP": ("hvac.status",),
    "GET_CHARGE_TIME": ("ev.status",), "GET_CHARGING_STATUS": ("ev.status",),
    "GET_COOLANT_TEMP": ("car.status", "engine.status"), "GET_DATE": ("assistant.smalltalk",), "GET_TIME": ("assistant.smalltalk",),
    "GET_DOOR_STATUS": ("car.status",), "GET_ENERGY_CONSUMPTION": ("ev.status",), "GET_ENGINE_RPM": ("engine.status",),
    "GET_FUEL_ECONOMY": ("engine.status",), "GET_FUEL_LEVEL": ("car.status",), "GET_GEAR_STATUS": ("car.status.more",),
    "GET_ODOMETER": ("car.status",), "GET_OUTSIDE_TEMP": ("hvac.status",), "GET_RANGE": ("car.status", "ev.status"),
    "GET_SERVICE_DUE": ("car.status",), "GET_SPEED": ("car.status",), "GET_TRIP_A": ("car.status",), "GET_TRIP_B": ("car.status",),
    "GET_TYRE_PRESSURE": ("car.status",), "GET_WARNINGS": ("car.status",),
    "GLOVEBOX_CLOSE": ("boot.set",), "GLOVEBOX_OPEN": ("boot.set",),
    "GOODBYE": ("assistant.smalltalk",), "GREETING": ("assistant.smalltalk",), "THANK_YOU": ("assistant.smalltalk",),
    "TELL_JOKE": ("assistant.smalltalk",), "TELL_STORY": ("assistant.smalltalk",),
    "HEADLIGHT_OFF": ("light.exterior",), "HEADLIGHT_ON": ("light.exterior",),
    "HVAC_AC_OFF": ("hvac.power",), "HVAC_AC_ON": ("hvac.power",),
    "HVAC_AUTO_OFF": ("hvac.auto",), "HVAC_AUTO_ON": ("hvac.auto",),
    "HVAC_CLIMATE_OFF": ("hvac.power", "hvac.auto"), "HVAC_CLIMATE_ON": ("hvac.power", "hvac.auto"),
    "HVAC_FAN_DECREASE": ("hvac.fan.adjust",), "HVAC_FAN_INCREASE": ("hvac.fan.adjust",),
    "HVAC_FRONT_DEFOG_OFF": ("hvac.defrost",), "HVAC_FRONT_DEFOG_ON": ("hvac.defrost",),
    "HVAC_REAR_DEFOG_OFF": ("hvac.defrost",), "HVAC_REAR_DEFOG_ON": ("hvac.defrost",),
    "HVAC_INCREASE_COOLING": ("hvac.temp.adjust",), "HVAC_INCREASE_HEATING": ("hvac.temp.adjust",),
    "HVAC_RECIRCULATION_OFF": ("hvac.air_source",), "HVAC_RECIRCULATION_ON": ("hvac.air_source",),
    "HVAC_SET_FAN_SPEED": ("hvac.fan.set",), "HVAC_SET_TEMPERATURE": ("hvac.temp.set",),
    "HVAC_TEMPERATURE_DECREASE": ("hvac.temp.adjust",), "HVAC_TEMPERATURE_INCREASE": ("hvac.temp.adjust",),
    "MEDIA_NEXT": ("media.control",), "MEDIA_PAUSE": ("media.control",), "MEDIA_PREVIOUS": ("media.control",),
    "MEDIA_RESUME": ("media.control",), "MEDIA_STOP": ("media.control",), "MEDIA_PLAY": ("media.control", "media.play"),
    "MEDIA_PLAY_ARTIST": ("media.play",), "MEDIA_PLAY_CONTEXT": ("media.play",), "MEDIA_PLAY_GENRE": ("media.play",), "MEDIA_PLAY_SONG": ("media.play",),
    "YOUTUBE_SEARCH_VIDEO": ("media.play", "media.app", "app.open"),
    "MESSAGE_COMPOSE": ("msg.draft",), "WHATSAPP_MESSAGE": ("msg.draft",),
    "MIRROR_FOLD": ("mirror.fold",), "MIRROR_UNFOLD": ("mirror.fold",),
    "NAVIGATE_DESTINATION": ("nav.to", "nav.saved"), "NAV_CANCEL": ("nav.stop",), "NAV_FIND_NEARBY": ("nav.nearby",),
    "NAV_GET_DISTANCE": ("nav.info",), "NAV_GET_ETA": ("nav.info",), "NAV_TRAFFIC": ("nav.info",),
    "ONLINE_WEATHER": ("weather.get",), "OUT_OF_SCOPE": ("none",),
    "PHONE_ANSWER_CALL": ("call.control",), "PHONE_END_CALL": ("call.control",), "PHONE_REJECT_CALL": ("call.control",),
    "PHONE_CALL_CONTACT": ("call.place", "call.dial"), "PHONE_READ_MESSAGES": ("msg.read",),
    "RADIO_TUNE": ("media.source",),
    "REAR_WIPER_OFF": ("wiper.set",), "REAR_WIPER_ON": ("wiper.set",), "WIPER_OFF": ("wiper.set",), "WIPER_ON": ("wiper.set",),
    "WIPER_SPEED_DECREASE": ("wiper.set",), "WIPER_SPEED_INCREASE": ("wiper.set",),
    "REPEAT_RESPONSE": ("assistant.control",),
    "SEAT_HEATER_OFF": ("seat.heat",), "SEAT_HEATER_ON": ("seat.heat",), "SEAT_VENTILATION_OFF": ("seat.vent",), "SEAT_VENTILATION_ON": ("seat.vent",),
    "SET_LANGUAGE": ("assistant.settings",),
    "SHOW_HOME_SCREEN": ("home.screen",), "SHOW_MAP": ("app.open", "nav.route"),
    "SHOW_REAR_CAMERA": ("camera.view",), "SHOW_SURROUND_CAMERA": ("camera.view",),
    "STEERING_HEATER_OFF": ("steering.heat",), "STEERING_HEATER_ON": ("steering.heat",),
    "SUNROOF_CLOSE": ("sunroof.set",), "SUNROOF_OPEN": ("sunroof.set",), "TRUNK_CLOSE": ("boot.set",), "TRUNK_OPEN": ("boot.set",),
    "VEHICLE_MANUAL_QUERY": ("manual.ask",),
    "VOLUME_DECREASE": ("volume.adjust",), "VOLUME_INCREASE": ("volume.adjust",), "VOLUME_MUTE": ("volume.mute",),
    "VOLUME_UNMUTE": ("volume.mute",), "VOLUME_SET": ("volume.set",),
    "WINDOW_CLOSE": ("win.set",), "WINDOW_OPEN": ("win.set",),
}
# "Is X on?" intents: the status action is right, and so is the matching control action (the model may read it either way).
STATUS = {
    "HVAC_AC_STATUS": ("hvac.status", "hvac.power"), "HVAC_AUTO_STATUS": ("hvac.status", "hvac.auto"),
    "HVAC_CLIMATE_STATUS": ("hvac.status", "hvac.power", "hvac.auto"),
    "HVAC_FRONT_DEFOG_STATUS": ("hvac.status", "hvac.defrost"), "HVAC_REAR_DEFOG_STATUS": ("hvac.status", "hvac.defrost"),
    "HVAC_RECIRCULATION_STATUS": ("hvac.status", "hvac.air_source"),
    "AMBIENT_LIGHT_STATUS": ("light.ambient.power",), "CABIN_LIGHT_STATUS": ("light.cabin",), "FOG_LIGHT_STATUS": ("light.exterior",),
    "HEADLIGHT_STATUS": ("light.exterior",), "DARK_MODE_STATUS": ("display.mode",),
    "REAR_WIPER_STATUS": ("wiper.set",), "WIPER_STATUS": ("wiper.set",),
    "SEAT_HEATER_STATUS": ("seat.heat",), "SEAT_VENTILATION_STATUS": ("seat.vent",), "STEERING_HEATER_STATUS": ("steering.heat",),
}
UNMAPPED = {  # no Vega action: Bluetooth/Wi-Fi/hotspot toggles, shuffle/repeat, app back, calculator, news/sports,
    # general knowledge, multi-step and dialogue-manager cases, safety triage. Scored for information only.
    "APP_BACK", "BLUETOOTH_OFF", "BLUETOOTH_ON", "BLUETOOTH_STATUS", "CALCULATE", "CLARIFY_REQUIRED", "CORRECTION",
    "GENERAL_KNOWLEDGE", "HOTSPOT_OFF", "HOTSPOT_ON", "HOTSPOT_STATUS", "MULTI_ACTION", "NEGATED_REQUEST", "ONLINE_NEWS",
    "ONLINE_SPORTS", "REPEAT_OFF", "REPEAT_ON", "REPEAT_STATUS", "SHUFFLE_OFF", "SHUFFLE_ON", "SHUFFLE_STATUS",
    "UNSUPPORTED_SAFETY_ACTION", "URGENT_SAFETY_TRIAGE", "WIFI_OFF", "WIFI_ON", "WIFI_STATUS",
}


def acceptable(intent):
    """(set of right actions, 'mapped' | 'unmapped')"""
    if intent in P:
        return set(P[intent]), "mapped"
    if intent in STATUS:
        return set(STATUS[intent]), "mapped"
    return set(), "unmapped"
