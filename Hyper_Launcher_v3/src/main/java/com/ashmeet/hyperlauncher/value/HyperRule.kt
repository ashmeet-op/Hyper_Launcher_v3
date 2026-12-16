package com.ashmeet.hyperlauncher.value

import com.ashmeet.hyperlauncher.utils.Architecture

class HyperRule(
    val action: String? = null,
    val os: OSDescriptor? = null
) {
    fun getPrecedenceLevel(): Int {
        val currentOs = os ?: return 1
        return 1 + currentOs.getPrecedenceLevel()
    }

    fun matches(): Boolean {
        val currentOs = os ?: return true
        return currentOs.matches()
    }

    class OSDescriptor(
        val name: String? = null,
        val version: String? = null,
        val arch: String? = null
    ) {
        fun getPrecedenceLevel(): Int {
            var precedence = 0
            if (name != null) precedence += 1
            if (version != null) precedence += 2
            if (arch != null) precedence += 3
            return precedence
        }

        fun matches(): Boolean {
            return propertyMatches(name, "linux") &&
                    propertyMatches(arch, Architecture.archAsString(Architecture.getDeviceArchitecture())) &&
                    version == null
        }

        companion object {
            private fun propertyMatches(value: String?, expected: String?): Boolean {
                return value == null || value == expected
            }
        }
    }

    companion object {
        fun ruleSetCheck(rules: Array<HyperRule>?): String {
            if (rules == null) return "disallow"
            var precedenceLevel = 0
            var action = "disallow"
            for (rule in rules) {
                val ruleLevel = rule.getPrecedenceLevel()
                if (ruleLevel <= precedenceLevel) {
                    continue
                }
                if (rule.matches()) {
                    if (rule.action != null) {
                        action = rule.action!!
                    }
                }
                precedenceLevel = ruleLevel
            }
            return action
        }
    }
}
