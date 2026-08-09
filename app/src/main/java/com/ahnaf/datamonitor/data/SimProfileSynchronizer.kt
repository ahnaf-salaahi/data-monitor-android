package com.ahnaf.datamonitor.data

import com.ahnaf.datamonitor.data.local.entity.SimProfile
import com.ahnaf.datamonitor.data.repository.SimProfileRepository
import com.ahnaf.datamonitor.network.SimSubscription

class SimProfileSynchronizer(private val repository: SimProfileRepository) {
    suspend fun synchronize(detectedSubscriptions: List<SimSubscription>) {
        detectedSubscriptions.forEach { detected ->
            val existing = repository.getBySubscriptionId(detected.subscriptionId)
            val carrier = detected.carrierName ?: detected.displayName ?: "Unavailable"
            repository.save(
                existing?.copy(
                    slotIndex = detected.slotIndex,
                    carrierName = carrier,
                ) ?: SimProfile(
                    subscriptionId = detected.subscriptionId,
                    slotIndex = detected.slotIndex,
                    carrierName = carrier,
                ),
            )
        }
    }
}
