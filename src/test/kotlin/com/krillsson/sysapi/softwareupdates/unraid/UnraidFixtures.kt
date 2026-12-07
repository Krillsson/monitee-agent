package com.krillsson.sysapi.softwareupdates.unraid

fun pluginFile(
    name: String = "unassigned.devices",
    version: String = "2025.02.14",
    min: String? = "6.11.0"
) = """<?xml version='1.0' standalone='yes'?>
<!DOCTYPE PLUGIN [
<!ENTITY name		"$name">
<!ENTITY author		"dlandon">
<!ENTITY version	"$version">
<!ENTITY gitURL		"https://raw.githubusercontent.com/unraid/&name;/master">
<!ENTITY pluginURL	"&gitURL;/&name;.plg">
]>

<PLUGIN name="&name;"
		author="&author;"
		version="&version;"
		pluginURL="&pluginURL;"
		icon="unlink"
		${min?.let { "min=\"$it\"" }.orEmpty()}>

<CHANGES>
###&version;
- Fix: a &amp; b
</CHANGES>
<FILE Run="/bin/bash">
<INLINE>
echo "&name; installed"
</INLINE>
</FILE>
</PLUGIN>
"""

fun pluginUrl(name: String = "unassigned.devices") = "https://raw.githubusercontent.com/unraid/$name/master/$name.plg"
