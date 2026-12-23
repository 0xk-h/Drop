package com.drop.expenses

import android.app.Application
import com.drop.expenses.data.DropDatabase

class DropApp : Application() {
    val dao by lazy { DropDatabase.open(this).dao() }
}
