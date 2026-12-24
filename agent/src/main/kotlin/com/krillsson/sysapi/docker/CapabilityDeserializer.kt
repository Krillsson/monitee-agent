package com.krillsson.sysapi.docker

import com.fasterxml.jackson.core.JsonParser
import com.fasterxml.jackson.databind.DeserializationContext
import com.fasterxml.jackson.databind.deser.std.StdDeserializer
import com.github.dockerjava.api.model.Capability

class CapabilityDeserializer : StdDeserializer<Capability>(Capability::class.java) {

    companion object {
        private const val KERNEL_CAPABILITY_PREFIX = "CAP_"
    }

    override fun deserialize(parser: JsonParser, context: DeserializationContext): Capability? {
        val name = parser.valueAsString.removePrefix(KERNEL_CAPABILITY_PREFIX)
        return Capability.entries.firstOrNull { it.name == name }
    }
}
