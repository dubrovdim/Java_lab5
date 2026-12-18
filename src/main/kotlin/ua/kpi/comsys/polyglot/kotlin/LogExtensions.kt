@file:JvmName("RepositoryExtensionsKt")

package ua.kpi.comsys.polyglot.kotlin

import ua.kpi.comsys.polyglot.java.JavaServerLogRepository

fun JavaServerLogRepository.clusterBadge(): String =
    "=== CLUSTER: ${getClusterRegion()} ==="
