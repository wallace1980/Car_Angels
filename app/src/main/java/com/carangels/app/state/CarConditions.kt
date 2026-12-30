package com.carangels.app.state

import com.carangels.app.data.GarageRepository
import com.carangels.app.data.ServiceDao
import com.carangels.app.data.StateDao
import com.carangels.app.service.InspectionRules
import com.carangels.app.service.ServicePlan
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.LocalDate

/** Keeps the state of a car up to date with everything the app knows about it. */
class CarConditions(private val garage: GarageRepository, private val service: ServiceDao, private val state: StateDao) {
    fun observe(carId: String): Flow<CarCondition> {
        val plan = combine(garage.observeCar(carId), service.observeServices(carId), service.observeOdometer(carId)) { car, services, readings ->
            car to ServicePlan.of(services, car?.odometerKm, ServicePlan.kmPerYear(readings), LocalDate.now())
        }
        return combine(plan, service.observeInspections(carId), state.observeOutServices(carId), state.observePoints(carId)) { (car, due), inspections, work, own ->
            val next = car?.let { InspectionRules.nextDue(inspections.firstOrNull()?.inspection, InspectionRules.forCar(it)) }
            CarCondition.of(due, inspections, next, work, own)
        }
    }
}
