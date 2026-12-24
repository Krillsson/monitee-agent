package com.krillsson.monitee.desktop.service

fun fixture(name: String): String =
    requireNotNull(object {}.javaClass.getResource("/service/$name")) { "missing fixture $name" }.readText()
