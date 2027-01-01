package com.cereal.client.infrastructure.data.datasource.database.integration

import com.cereal.client.domain.model.datasets.CustomDatasetGroup
import com.cereal.client.domain.model.datasets.CustomDatasetItem
import com.cereal.client.domain.model.proxy.Proxy
import com.cereal.client.domain.model.proxy.ProxyGroup
import com.cereal.client.domain.model.script.configuration.ConfigItemType
import com.cereal.client.domain.model.script.configuration.ConfigValue
import com.cereal.client.domain.model.script.configuration.ScriptConfigurationItemDefinition
import com.cereal.client.infrastructure.data.datasource.database.room.RoomDatasetDataSource
import com.cereal.client.infrastructure.data.datasource.database.room.RoomProxyDataSource
import com.cereal.client.infrastructure.data.datasource.database.room.mapper.DatasetMapper
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.util.UUID
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** File imports store their rows in one transaction; checks that against real SQLite. */
@OptIn(ExperimentalTime::class)
class BulkImportIntegrationTest : RoomUserDatabaseTestBase() {
    private val definition =
        ScriptConfigurationItemDefinition(
            name = "field",
            description = "description",
            key = "key",
            position = 0,
            type = ConfigItemType.StringConfigItem,
            isNullable = false,
            stateModifier = null,
            isScriptIdentifier = false,
        )

    private fun proxy(
        address: String,
        id: UUID = UUID.randomUUID(),
    ) = Proxy(id, address, 80, "user", "pass")

    @Test
    fun `updateOrCreateProxies updates existing proxies and adds new ones`() =
        runTest {
            val dataSource = RoomProxyDataSource(roomDatabases)
            val group = ProxyGroup(UUID.randomUUID().toString(), "Group", 0, emptySequence())
            dataSource.createProxyGroup(testUser, group)
            val existing = proxy("10.0.0.1")
            dataSource.updateOrCreateProxy(testUser, existing, group.id)

            dataSource.updateOrCreateProxies(testUser, listOf(proxy("10.0.0.9", existing.id), proxy("10.0.0.2")), group.id)

            assertEquals(setOf("10.0.0.9", "10.0.0.2"), dataSource.getProxiesFromGroup(testUser, group.id).map { it.address }.toSet())
            assertEquals(2, dataSource.getProxiesInGroupCount(testUser, group.id))
        }

    @Test
    fun `createOrUpdateDatasets stores every item, and an existing one once`() =
        runTest {
            val dataSource = RoomDatasetDataSource(roomDatabases, DatasetMapper())
            val group = CustomDatasetGroup(UUID.randomUUID().toString(), "Group", 0, listOf(definition), emptySequence(), Instant.fromEpochSeconds(0))
            dataSource.createDatasetGroup(testUser, group)
            val items = List(3) { CustomDatasetItem(UUID.randomUUID(), mapOf("key" to ConfigValue.StringValue("value $it"))) }
            dataSource.createOrUpdateDataset(testUser, items.first(), group.id)

            dataSource.createOrUpdateDatasets(testUser, items, group.id)

            val stored = dataSource.getDatasetsFromGroup(testUser, group.id)
            assertEquals(items.associate { it.id to it.fields }, stored.associate { it.id to it.fields })
            assertEquals(3, dataSource.getDatasetsInGroupCount(testUser, group.id))
        }
}
