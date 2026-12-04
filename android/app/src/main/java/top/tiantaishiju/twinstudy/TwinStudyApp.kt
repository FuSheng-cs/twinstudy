package top.tiantaishiju.twinstudy

import android.app.Application
import android.content.Context
import top.tiantaishiju.twinstudy.data.StudyRepository

class TwinStudyApp : Application() {
    lateinit var repository: StudyRepository
        private set

    override fun onCreate() {
        super.onCreate()
        repository = StudyRepository(this)
    }

    companion object {
        fun from(context: Context): TwinStudyApp {
            return context.applicationContext as TwinStudyApp
        }
    }
}
