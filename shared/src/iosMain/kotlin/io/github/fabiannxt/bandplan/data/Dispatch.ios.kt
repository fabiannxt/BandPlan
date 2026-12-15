package io.github.fabiannxt.bandplan.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

actual fun ioDispatcher(): CoroutineDispatcher = Dispatchers.IO
