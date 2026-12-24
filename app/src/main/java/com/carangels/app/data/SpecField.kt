package com.carangels.app.data

import androidx.annotation.StringRes
import com.carangels.app.R

enum class SpecGroup(@StringRes val label: Int) {
    IDENTITY(R.string.spec_group_identity),
    ENGINE(R.string.spec_group_engine),
    DRIVETRAIN(R.string.spec_group_drivetrain),
    CHASSIS(R.string.spec_group_chassis),
    ELECTRICAL(R.string.spec_group_electrical),
    SERVICE(R.string.spec_group_service),
    FINISH(R.string.spec_group_finish),
}

/**
 * Details a parts supplier may ask for. Names are stored in the database: add fields freely, but do not rename them.
 *
 * @param identifies true for numbers that identify this exact car. They can be left off a shared card and are never
 * given to the assistant.
 */
enum class SpecField(
    val group: SpecGroup,
    @StringRes val label: Int,
    @StringRes val example: Int,
    val identifies: Boolean = false,
) {
    ENGINE_NUMBER(SpecGroup.IDENTITY, R.string.spec_engine_number, R.string.spec_engine_number_hint, identifies = true),
    GEARBOX_NUMBER(SpecGroup.IDENTITY, R.string.spec_gearbox_number, R.string.spec_gearbox_number_hint, identifies = true),
    BUILD_DATE(SpecGroup.IDENTITY, R.string.spec_build_date, R.string.spec_build_date_hint),
    BODY_STYLE(SpecGroup.IDENTITY, R.string.spec_body_style, R.string.spec_body_style_hint),
    MARKET(SpecGroup.IDENTITY, R.string.spec_market, R.string.spec_market_hint),
    STEERING_SIDE(SpecGroup.IDENTITY, R.string.spec_steering_side, R.string.spec_steering_side_hint),

    ENGINE_CODE(SpecGroup.ENGINE, R.string.spec_engine_code, R.string.spec_engine_code_hint),
    DISPLACEMENT(SpecGroup.ENGINE, R.string.spec_displacement, R.string.spec_displacement_hint),
    POWER(SpecGroup.ENGINE, R.string.spec_power, R.string.spec_power_hint),
    FUEL(SpecGroup.ENGINE, R.string.spec_fuel, R.string.spec_fuel_hint),
    FUEL_SYSTEM(SpecGroup.ENGINE, R.string.spec_fuel_system, R.string.spec_fuel_system_hint),
    IGNITION(SpecGroup.ENGINE, R.string.spec_ignition, R.string.spec_ignition_hint),

    GEARBOX(SpecGroup.DRIVETRAIN, R.string.spec_gearbox, R.string.spec_gearbox_hint),
    DRIVEN_WHEELS(SpecGroup.DRIVETRAIN, R.string.spec_driven_wheels, R.string.spec_driven_wheels_hint),
    FINAL_DRIVE(SpecGroup.DRIVETRAIN, R.string.spec_final_drive, R.string.spec_final_drive_hint),

    FRONT_BRAKES(SpecGroup.CHASSIS, R.string.spec_front_brakes, R.string.spec_brakes_hint),
    REAR_BRAKES(SpecGroup.CHASSIS, R.string.spec_rear_brakes, R.string.spec_brakes_hint),
    SUSPENSION(SpecGroup.CHASSIS, R.string.spec_suspension, R.string.spec_suspension_hint),
    WHEELS(SpecGroup.CHASSIS, R.string.spec_wheels, R.string.spec_wheels_hint),
    TYRES(SpecGroup.CHASSIS, R.string.spec_tyres, R.string.spec_tyres_hint),

    VOLTAGE(SpecGroup.ELECTRICAL, R.string.spec_voltage, R.string.spec_voltage_hint),
    BATTERY(SpecGroup.ELECTRICAL, R.string.spec_battery, R.string.spec_battery_hint),
    CHARGING(SpecGroup.ELECTRICAL, R.string.spec_charging, R.string.spec_charging_hint),

    ENGINE_OIL(SpecGroup.SERVICE, R.string.spec_engine_oil, R.string.spec_oil_hint),
    OIL_FILTER(SpecGroup.SERVICE, R.string.spec_oil_filter, R.string.spec_part_hint),
    GEARBOX_OIL(SpecGroup.SERVICE, R.string.spec_gearbox_oil, R.string.spec_oil_hint),
    COOLANT(SpecGroup.SERVICE, R.string.spec_coolant, R.string.spec_coolant_hint),
    BRAKE_FLUID(SpecGroup.SERVICE, R.string.spec_brake_fluid, R.string.spec_brake_fluid_hint),
    SPARK_PLUGS(SpecGroup.SERVICE, R.string.spec_spark_plugs, R.string.spec_part_hint),

    PAINT_CODE(SpecGroup.FINISH, R.string.spec_paint_code, R.string.spec_paint_code_hint),
    TRIM_CODE(SpecGroup.FINISH, R.string.spec_trim_code, R.string.spec_trim_code_hint),
}
