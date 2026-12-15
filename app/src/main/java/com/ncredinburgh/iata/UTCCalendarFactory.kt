/*
 * Copyright 2015 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.ncredinburgh.iata

import java.time.Year
import java.util.Calendar
import kotlin.math.abs

/**
 * This class provides static factory methods for creating [Calendar] instances in UTC.
 */
object UTCCalendarFactory {
    @JvmStatic
    fun getInstanceForDayOfYear(dayOfYear: Int): Calendar {
        val now = Calendar.getInstance()

        val year = now[Calendar.YEAR]
        // A lenient Calendar would turn day 366 into January 1 in a common year.
        val years = if (dayOfYear == 366) {
            (year - 8..year + 8).filter { Year.isLeap(it.toLong()) }
        } else {
            listOf(year, year - 1, year + 1)
        }
        return years.map { candidate ->
            (now.clone() as Calendar).apply {
                set(Calendar.YEAR, candidate)
                set(Calendar.DAY_OF_YEAR, dayOfYear)
            }
        }.minBy { abs(it.timeInMillis - now.timeInMillis) }
    }
}
