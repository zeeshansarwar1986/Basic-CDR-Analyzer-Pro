package com.cdr.analyzer

import android.app.Application
import com.cdr.analyzer.data.local.CdrDatabase
import com.cdr.analyzer.data.repository.CdrRepository

class CdrAnalyzerApp : Application() {
    val database: CdrDatabase by lazy { CdrDatabase.getInstance(this) }
    val repository: CdrRepository by lazy { CdrRepository(database) }
}
