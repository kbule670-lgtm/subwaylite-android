package com.subwaylite.au.data

import java.util.PriorityQueue

class RouteEngine(private val db: SubwayDatabase) {

    private data class Node(val station: String, val lineKey: String)
    private data class State(val node: Node, val cost: Int, val stops: Int, val transfers: Int) : Comparable<State> {
        override fun compareTo(other: State): Int = this.cost.compareTo(other.cost)
    }

    fun computeRoutes(cityCode: String, fromStation: String, toStation: String): List<RoutePlan> {
        if (fromStation == toStation) return emptyList()
        val lineMap = db.getAllLineSequences(cityCode)
        if (lineMap.isEmpty()) return emptyList()

        val lineInfoByKey = lineMap.keys.associateBy { it.key }
        val adj = HashMap<Node, MutableList<Pair<Node, Boolean>>>() // Boolean = isTransfer
        val stationLines = HashMap<String, MutableList<String>>()

        for ((line, stations) in lineMap) {
            for (i in stations.indices) {
                val st = stations[i]
                stationLines.getOrPut(st) { mutableListOf() }.add(line.key)
                val curr = Node(st, line.key)
                if (i + 1 < stations.size) {
                    val nxt = Node(stations[i + 1], line.key)
                    adj.getOrPut(curr) { mutableListOf() }.add(nxt to false)
                    adj.getOrPut(nxt) { mutableListOf() }.add(curr to false)
                }
            }
        }

        for ((st, lks) in stationLines) {
            val uniq = lks.distinct()
            if (uniq.size > 1) {
                for (a in uniq) {
                    for (b in uniq) {
                        if (a != b) {
                            adj.getOrPut(Node(st, a)) { mutableListOf() }.add(Node(st, b) to true)
                        }
                    }
                }
            }
        }

        val strategies = listOf(
            Triple("推荐方案", 3, 7),
            Triple("少换乘", 2, 18),
            Triple("少坐站", 4, 3)
        )

        val plans = mutableListOf<RoutePlan>()
        val seenSignatures = mutableSetOf<String>()

        for ((label, stopWeight, transferWeight) in strategies) {
            val plan = dijkstra(fromStation, toStation, adj, stationLines, lineInfoByKey, label, stopWeight, transferWeight)
            if (plan != null) {
                val sig = plan.segments.joinToString("|") { "${it.lineKey}:${it.stations.first()}->${it.stations.last()}" }
                if (seenSignatures.add(sig)) {
                    plans.add(plan)
                }
            }
        }
        return plans
    }

    private fun dijkstra(
        from: String,
        to: String,
        adj: Map<Node, List<Pair<Node, Boolean>>>,
        stationLines: Map<String, List<String>>,
        lineInfoByKey: Map<String, LineInfo>,
        label: String,
        stopWeight: Int,
        transferWeight: Int
    ): RoutePlan? {
        val startLines = stationLines[from]?.distinct() ?: return null
        if (stationLines[to].isNullOrEmpty()) return null

        val dist = HashMap<Node, Int>()
        val prev = HashMap<Node, Node>()
        val pq = PriorityQueue<State>()

        for (lk in startLines) {
            val startNode = Node(from, lk)
            dist[startNode] = 0
            pq.add(State(startNode, 0, 0, 0))
        }

        var goalState: State? = null
        while (pq.isNotEmpty()) {
            val cur = pq.poll() ?: break
            if (cur.cost > (dist[cur.node] ?: Int.MAX_VALUE)) continue
            if (cur.node.station == to) {
                goalState = cur
                break
            }
            for ((nextNode, isTransfer) in adj[cur.node].orEmpty()) {
                val newCost = cur.cost + if (isTransfer) transferWeight else stopWeight
                if (newCost < (dist[nextNode] ?: Int.MAX_VALUE)) {
                    dist[nextNode] = newCost
                    prev[nextNode] = cur.node
                    pq.add(
                        State(
                            node = nextNode,
                            cost = newCost,
                            stops = cur.stops + if (isTransfer) 0 else 1,
                            transfers = cur.transfers + if (isTransfer) 1 else 0
                        )
                    )
                }
            }
        }

        val end = goalState ?: return null
        val path = mutableListOf<Node>()
        var curr: Node? = end.node
        while (curr != null) {
            path.add(curr)
            curr = prev[curr]
        }
        path.reverse()

        // Collapse path into line segments
        val segments = mutableListOf<RouteSegment>()
        var segLine = path.first().lineKey
        var segStations = mutableListOf(path.first().station)
        for (i in 1 until path.size) {
            val n = path[i]
            if (n.lineKey == segLine) {
                if (segStations.last() != n.station) segStations.add(n.station)
            } else {
                if (segStations.size >= 2) {
                    val info = lineInfoByKey[segLine]
                    segments.add(
                        RouteSegment(
                            lineKey = segLine,
                            lineName = info?.name ?: segLine,
                            colorHex = info?.colorHex ?: "1976D2",
                            stations = segStations.toList()
                        )
                    )
                }
                segLine = n.lineKey
                segStations = mutableListOf(n.station)
            }
        }
        if (segStations.size >= 2) {
            val info = lineInfoByKey[segLine]
            segments.add(
                RouteSegment(
                    lineKey = segLine,
                    lineName = info?.name ?: segLine,
                    colorHex = info?.colorHex ?: "1976D2",
                    stations = segStations.toList()
                )
            )
        }
        if (segments.isEmpty()) return null

        val stops = segments.sumOf { (it.stations.size - 1).coerceAtLeast(0) }
        val transfers = (segments.size - 1).coerceAtLeast(0)
        val estMin = (stops * 2.5 + transfers * 5 + 2).toInt().coerceAtLeast(3)
        val estFare = when {
            stops <= 4 -> 3
            stops <= 9 -> 4
            stops <= 15 -> 5
            stops <= 22 -> 6
            else -> 7
        }
        return RoutePlan(label, segments, stops, transfers, estMin, estFare)
    }
}
