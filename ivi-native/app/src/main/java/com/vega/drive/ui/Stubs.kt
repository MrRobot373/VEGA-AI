package com.vega.drive.ui
import androidx.compose.runtime.Composable
import com.vega.drive.state.CarState
import java.time.LocalTime
@Composable fun ControlsPanel(car: CarState) {}
@Composable fun ClimatePanel(car: CarState) {}
@Composable fun PhonePanel(car: CarState) {}
@Composable fun AppsPanel(car: CarState) {}
@Composable fun EnergyPanel(car: CarState) {}
@Composable fun CalendarPanel(car: CarState, cockpit: Cockpit, now: LocalTime) {}
@Composable fun CameraPanel(car: CarState) {}
@Composable fun WeatherPanel(car: CarState, now: LocalTime) {}
@Composable fun ManualPanel() {}
