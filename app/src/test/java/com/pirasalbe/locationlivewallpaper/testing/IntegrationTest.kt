package com.pirasalbe.locationlivewallpaper.testing

/**
 * Marks tests that build real Android components (a Robolectric activity) instead of a single
 * unit - `*BehaviorTest` and `*SmokeTest`.
 *
 * The default `testDebugUnitTest` runs everything. Filter with
 * `-PtestCategory=unit` (everything else) or `-PtestCategory=integration` (only these).
 */
interface IntegrationTest
