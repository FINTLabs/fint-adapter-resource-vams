package no.fintlabs.fintadapterresourcevams

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.fasterxml.jackson.module.kotlin.readValue
import no.fintlabs.adapter.models.sync.SyncPageEntry
import no.fintlabs.fintadapterresourcevams.model.vams.ResourceCollection
import no.fintlabs.fintadapterresourcevams.model.vams.eiendeler.datautstyr.MaskinGruppeMedlemsskap
import no.fintlabs.fintadapterresourcevams.model.vams.eiendeler.datautstyr.MaskinGruppering
import no.fintlabs.fintadapterresourcevams.model.vams.eiendeler.datautstyr.Maskinvare
import no.fintlabs.fintadapterresourcevams.model.vams.eiendeler.kodeverk.MaskinvareKategori
import no.fintlabs.fintadapterresourcevams.model.vams.eiendeler.kodeverk.Plattform
import no.fintlabs.fintadapterresourcevams.model.vams.eiendeler.kodeverk.Status
import no.novari.fint.model.resource.ressurs.datautstyr.DigitalEnhetResource
import no.novari.fint.model.resource.ressurs.datautstyr.EnhetsgruppeResource
import no.novari.fint.model.resource.ressurs.datautstyr.EnhetsgruppemedlemskapResource
import no.novari.fint.model.resource.ressurs.kodeverk.EnhetstypeResource
import no.novari.fint.model.resource.ressurs.kodeverk.PlattformResource
import no.novari.fint.model.resource.ressurs.kodeverk.StatusResource
import tools.jackson.databind.json.JsonMapper
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ModelConvertionTests {
    @Test
    fun `VAMS hardware 13622 sends PC enhetstype by system ID`() {
        val mapper = JsonMapper.builder().build()
        val hardwareType = mapper.typeFactory.constructParametricType(ResourceCollection::class.java, Maskinvare::class.java)
        val hardware: ResourceCollection<Maskinvare> = mapper.readValue(fixture("Maskinvare13622.json"), hardwareType)

        val maskinvare = hardware.embedded.entries.single()
        val inputJson = jacksonObjectMapper().readTree(mapper.writeValueAsString(maskinvare))
        assertEquals("13622", inputJson["systemId"]["identifikatorverdi"].asText())
        assertEquals("5", inputJson["_links"]["maskinvarekategori"][0]["href"].asText().substringAfterLast("/"))

        val resource = requireNotNull(maskinvare.toFintModel())
        val entry = SyncPageEntry.of(resource.systemId.identifikatorverdi, resource)
        val json = jacksonObjectMapper().readTree(mapper.writeValueAsString(entry))

        assertEquals("13622", json["identifier"].asText())
        assertEquals("0bd4aa30-3b5c-4560-a496-813bde6919a7", json["resource"]["dataobjektId"]["identifikatorverdi"].asText())
        assertEquals("\${ressurs.kodeverk.enhetstype}/systemid/5", json["resource"]["_links"]["enhetstype"][0]["href"].asText())
        assertEquals("\${ressurs.kodeverk.status}/systemid/9", json["resource"]["_links"]["status"][0]["href"].asText())
    }

    @Test
    fun `production JSON mapper retains VAMS category links`() {
        val mapper = JsonMapper.builder().build()
        val hardwareType = mapper.typeFactory.constructParametricType(ResourceCollection::class.java, Maskinvare::class.java)
        val hardware: ResourceCollection<Maskinvare> = mapper.readValue(fixture("MaskinvareMock.json"), hardwareType)

        val resource = requireNotNull(hardware.embedded.entries[0].toFintModel())
        assertEquals("\${ressurs.kodeverk.enhetstype}/systemid/5", resource.enhetstype.single().href)
    }

    @Test
    fun `maskinvare toFintModel maps complete records and skips partial records`() {
        val jsonString = fixture("MaskinvareMock.json")
        val json: ResourceCollection<Maskinvare> = jacksonObjectMapper().readValue(jsonString)
        val maskinvare = json.embedded.entries

        assertEquals(2, maskinvare.size)

        val completeRecord: DigitalEnhetResource = requireNotNull(maskinvare[0].toFintModel())
        assertEquals("3d4abd58-84b6-46a6-9d45-dae7861116e7", completeRecord.dataobjektId.identifikatorverdi)
        assertEquals("OPCPF17SPGD", completeRecord.navn)
        assertEquals("PF17SPGD", completeRecord.serienummer)
        assertEquals("13324", completeRecord.systemId.identifikatorverdi)
        assertEquals(
            "https://api.felleskomponent.no/administrasjon/organisasjon/organisasjonselement/organisasjonskode/F40.44.13",
            completeRecord.administrator.single().href,
        )
        assertEquals("\${ressurs.kodeverk.enhetstype}/systemid/5", completeRecord.enhetstype.single().href)
        val publishedJson = jacksonObjectMapper().readTree(jacksonObjectMapper().writeValueAsString(completeRecord))
        assertEquals("\${ressurs.kodeverk.enhetstype}/systemid/5", publishedJson["_links"]["enhetstype"][0]["href"].asText())
        val pageEntry = SyncPageEntry.of("13324", completeRecord)
        val webClientJson = jacksonObjectMapper().readTree(JsonMapper.builder().build().writeValueAsString(pageEntry))
        assertEquals("13324", webClientJson["identifier"].asText())
        assertEquals("\${ressurs.kodeverk.enhetstype}/systemid/5", webClientJson["resource"]["_links"]["enhetstype"][0]["href"].asText())
        assertEquals("\${ressurs.kodeverk.plattform}/systemid/1000", completeRecord.plattform.single().href)
        assertEquals("\${ressurs.kodeverk.status}/systemid/9", completeRecord.status.single().href)

        assertNull(maskinvare[1].toFintModel())
    }

    @Test
    fun `maskinGruppering toFintModel maps singular mock`() {
        val jsonString = fixture("MaskinGrupperingMock.json")
        val json: ResourceCollection<MaskinGruppering> = jacksonObjectMapper().readValue(jsonString)
        val maskingruppering: MaskinGruppering =
            json.embedded.entries
                .iterator()
                .next()

        val enhetsgruppe: EnhetsgruppeResource = requireNotNull(maskingruppering.toFintModel())
        assertEquals("MaskinGruppe_", enhetsgruppe.navn)
        assertEquals("1234", enhetsgruppe.systemId.identifikatorverdi)
        assertEquals(
            "https://api.felleskomponent.no/administrasjon/organisasjon/organisasjonselement/organisasjonskode/123",
            enhetsgruppe.organisasjonsenhet.single().href,
        )
        assertEquals("\${ressurs.kodeverk.enhetstype}/systemid/5", enhetsgruppe.enhetstype.single().href)
        assertEquals("\${ressurs.kodeverk.plattform}/systemid/1000", enhetsgruppe.plattform.single().href)
    }

    @Test
    fun `maskinGruppering toFintModel returns null for records missing mandatory links`() {
        val jsonString = fixture("MaskinGrupperingSample.json")
        val json: ResourceCollection<MaskinGruppering> = jacksonObjectMapper().readValue(jsonString)
        val maskingruppering = json.embedded.entries

        assertEquals(3, maskingruppering.size)

        assertNull(maskingruppering[0].toFintModel())
        assertNotNull(maskingruppering[1].toFintModel())
        assertNotNull(maskingruppering[2].toFintModel())
    }

    @Test
    fun `category link uses system ID even when it matches another category code`() {
        val json: ResourceCollection<Maskinvare> =
            jacksonObjectMapper().readValue(fixture("MaskinvareMock.json"))

        val resource = requireNotNull(json.embedded.entries[0].toFintModel())
        assertEquals("\${ressurs.kodeverk.enhetstype}/systemid/5", resource.enhetstype.single().href)
        val publishedJson = jacksonObjectMapper().readTree(jacksonObjectMapper().writeValueAsString(resource))
        assertEquals("\${ressurs.kodeverk.enhetstype}/systemid/5", publishedJson["_links"]["enhetstype"][0]["href"].asText())
    }

    @Test
    fun `category link still accepts an unambiguous system ID`() {
        val json: ResourceCollection<Maskinvare> =
            jacksonObjectMapper().readValue(fixture("MaskinvareMock.json").replace("systemId/5", "systemId/86"))

        val resource = requireNotNull(json.embedded.entries[0].toFintModel())
        assertEquals("\${ressurs.kodeverk.enhetstype}/systemid/86", resource.enhetstype.single().href)
    }

    @Test
    fun `category link uses its ID without code lookup`() {
        val json: ResourceCollection<Maskinvare> =
            jacksonObjectMapper().readValue(fixture("MaskinvareMock.json").replace("systemId/5", "systemId/2"))

        val resource = requireNotNull(json.embedded.entries[0].toFintModel())
        assertEquals("\${ressurs.kodeverk.enhetstype}/systemid/2", resource.enhetstype.single().href)
    }

    @Test
    fun `category link maps directly without a category lookup`() {
        val json: ResourceCollection<Maskinvare> =
            jacksonObjectMapper().readValue(fixture("MaskinvareMock.json").replace("systemId/5", "systemId/999"))

        val resource = requireNotNull(json.embedded.entries[0].toFintModel())
        assertEquals("\${ressurs.kodeverk.enhetstype}/systemid/999", resource.enhetstype.single().href)
    }

    @Test
    fun `maskinGruppeMedlemsskap toFintModel maps real shape`() {
        val jsonString = fixture("MedlemskapSample.json")
        val json: ResourceCollection<MaskinGruppeMedlemsskap> = jacksonObjectMapper().readValue(jsonString)
        val medlemskap = json.embedded.entries

        assertEquals(2, medlemskap.size)

        val firstMembership: EnhetsgruppemedlemskapResource = requireNotNull(medlemskap[0].toFintModel())
        assertEquals("1080_13324", firstMembership.systemId.identifikatorverdi)
        assertEquals("\${ressurs.datautstyr.enhetsgruppe}/systemid/1080", firstMembership.enhetsgruppe.single().href)
        assertEquals("\${ressurs.datautstyr.digitalenhet}/systemid/13324", firstMembership.digitalEnhet.single().href)
    }

    @Test
    fun `maskinvareKategori toFintModel maps singular mock`() {
        val jsonString = fixture("MaskinvareKategoriSample.json")
        val json: ResourceCollection<MaskinvareKategori> = jacksonObjectMapper().readValue(jsonString)
        val maskinvarekategorier = json.embedded.entries

        assertEquals(5, maskinvarekategorier.size)

        val enhetstype: EnhetstypeResource = requireNotNull(maskinvarekategorier[0].toFintModel())
        assertEquals("1", enhetstype.kode)
        assertEquals("PC", enhetstype.navn)
        assertEquals("5", enhetstype.systemId.identifikatorverdi)
        assertNull(enhetstype.passiv)

        val lastEnhetstype: EnhetstypeResource = requireNotNull(maskinvarekategorier[4].toFintModel())
        assertEquals("5", lastEnhetstype.kode)
        assertEquals("Tynnklient", lastEnhetstype.navn)
        assertEquals("1075", lastEnhetstype.systemId.identifikatorverdi)
    }

    @Test
    fun `maskinvareKategori requires system ID even when code is present`() {
        val category = MaskinvareKategori(kode = "6", navn = "Annet")

        assertNull(category.toFintModel())
    }

    @Test
    fun `status toFintModel maps real shape`() {
        val jsonString = fixture("StatusSample.json")
        val json: ResourceCollection<Status> = jacksonObjectMapper().readValue(jsonString)
        val statuses = json.embedded.entries

        assertEquals(2, statuses.size)

        val status: StatusResource = requireNotNull(statuses[0].toFintModel())
        assertEquals("HARDWARE_STATUS", status.kode)
        assertEquals("I bruk", status.navn)
        assertEquals("9", status.systemId.identifikatorverdi)
        assertNull(status.passiv)
    }

    @Test
    fun `plattform toFintModel maps real shape`() {
        val jsonString = fixture("PlattformSample.json")
        val json: ResourceCollection<Plattform> = jacksonObjectMapper().readValue(jsonString)
        val plattformer = json.embedded.entries

        assertEquals(3, plattformer.size)

        val plattform: PlattformResource = requireNotNull(plattformer[2].toFintModel())
        assertEquals("WIN", plattform.kode)
        assertEquals("Windows", plattform.navn)
        assertEquals("1000", plattform.systemId.identifikatorverdi)
        assertNull(plattform.passiv)
    }

    private fun fixture(name: String): String =
        requireNotNull(javaClass.getResource("/fixtures/$name")) { "Missing test fixture: $name" }.readText()
}
