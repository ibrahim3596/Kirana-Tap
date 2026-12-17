package com.retailpos.app.data

import android.content.Context
import com.retailpos.app.cloud.CloudSyncCoordinator
import com.retailpos.app.database.RetailPosDatabase
import com.retailpos.app.ui.RetailMockStore
import com.retailpos.app.ui.RetailStoreContract

enum class RetailStoreMode {
    PersistentRoom,
    PrototypeFixture
}

object RetailStoreProvider {
    @Volatile
    var testOverrideMode: RetailStoreMode? = null

    fun provide(context: Context): RetailStoreContract = when (testOverrideMode) {
        RetailStoreMode.PrototypeFixture -> RetailMockStore()
        RetailStoreMode.PersistentRoom, null -> RoomRetailStore(
            database = RetailPosDatabase.getInstance(context.applicationContext),
            pinLockoutPrefs = context.applicationContext.getSharedPreferences("retailpos_pin_lockout", Context.MODE_PRIVATE),
        )
    }

    fun cloudCoordinator(context: Context): CloudSyncCoordinator =
        CloudSyncCoordinator(context.applicationContext, RetailPosDatabase.getInstance(context.applicationContext))
}
