package io.github.diegocarlesso.andmtr.core

import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.UnknownHostException

/** Turns whatever the user typed in the Host field into an address to trace. */
object TargetResolver {

    sealed interface Result {
        data class Ok(val address: InetAddress, val label: String) : Result
        data class Failed(val reason: String) : Result
    }

    fun resolve(input: String, version: IpVersion): Result {
        val host = input.trim().removeSurrounding("[", "]").substringBefore('/')
        if (host.isEmpty()) return Result.Failed("Enter a host name or IP address.")

        val candidates = try {
            InetAddress.getAllByName(host)
        } catch (error: UnknownHostException) {
            return Result.Failed("Could not resolve \"$host\".")
        }
        if (candidates.isEmpty()) return Result.Failed("Could not resolve \"$host\".")

        val chosen = when (version) {
            IpVersion.V4 -> candidates.firstOrNull { it is Inet4Address }
                ?: return Result.Failed("\"$host\" has no IPv4 address.")
            IpVersion.V6 -> candidates.firstOrNull { it is Inet6Address }
                ?: return Result.Failed("\"$host\" has no IPv6 address.")
            IpVersion.AUTO -> candidates.firstOrNull { it is Inet4Address } ?: candidates.first()
        }
        return Result.Ok(chosen, host)
    }
}
