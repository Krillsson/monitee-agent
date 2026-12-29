package com.krillsson.sysapi.bash

import com.krillsson.monitee.process.CommandRunner
import com.krillsson.monitee.process.ProcessCommandRunner
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class CommandRunnerConfiguration {

    @Bean
    fun commandRunner(): CommandRunner = ProcessCommandRunner(timeoutSeconds = 3)
}
