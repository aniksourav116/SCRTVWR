package srv.scrtvwr.preferences

import srv.scrtvwr.BuildConfig

val DEFAULT_DIRECTORY_GROUP_TOLERANCE_SECONDS: Long = if (BuildConfig.DEBUG) 30L else 120L

/** Zero keeps exact timestamp matches; the largest supported gap is one day. */
val DIRECTORY_GROUP_TOLERANCE_SECONDS_RANGE = 0L..86_400L
