package ma.projet.soapclient.ws

import ma.projet.soapclient.beans.Compte
import ma.projet.soapclient.beans.TypeCompte
import org.ksoap2.SoapEnvelope
import org.ksoap2.serialization.SoapObject
import org.ksoap2.serialization.SoapSerializationEnvelope
import org.ksoap2.transport.HttpTransportSE
import android.util.Log
import java.text.SimpleDateFormat
import java.util.*

class Service {
    // Namespace attendu par le serveur (corrigé d'après les logs serveur)
    private val NAMESPACE = "http://ws.tp13.example.com/"
    private val URL = "http://10.0.2.2:8082/services/ws"
    private val METHOD_GET_COMPTES = "getComptes"
    private val METHOD_CREATE_COMPTE = "createCompte"
    private val METHOD_DELETE_COMPTE = "deleteCompte"
    private val TAG = "ServiceSOAP"

    /**
     * Récupère la liste des comptes via le service SOAP.
     */
    fun getComptes(): List<Compte> {
        val request = SoapObject(NAMESPACE, METHOD_GET_COMPTES)
        val envelope = SoapSerializationEnvelope(SoapEnvelope.VER11).apply {
            dotNet = false
            setOutputSoapObject(request)
        }
        // Timeout 30s
        val transport = HttpTransportSE(URL, 30000)
        val comptes = mutableListOf<Compte>()

        try {
            transport.call("", envelope)
            val response = envelope.bodyIn as SoapObject
            for (i in 0 until response.propertyCount) {
                val soapCompte = response.getProperty(i) as SoapObject
                val compte = Compte(
                    id = soapCompte.getPropertySafelyAsString("id")?.toLongOrNull(),
                    solde = soapCompte.getPropertySafelyAsString("solde")?.toDoubleOrNull() ?: 0.0,
                    dateCreation = SimpleDateFormat("yyyy-MM-dd").parse(
                        soapCompte.getPropertySafelyAsString("dateCreation")
                    ) ?: Date(),
                    type = TypeCompte.valueOf(soapCompte.getPropertySafelyAsString("type"))
                )
                comptes.add(compte)
            }
        } catch (e: Exception) {
            e.printStackTrace()
            Log.e(TAG, "getComptes failed: ${e.message}")
        }

        return comptes
    }

    /**
     * Crée un nouveau compte via le service SOAP.
     * @param solde Solde initial du compte.
     * @param type Type du compte (COURANT ou EPARGNE).
     */
    // Retourne Pair(success:Boolean, message:String?) — message vaut null si tout va bien
    fun createCompte(solde: Double, type: TypeCompte): Pair<Boolean, String?> {
        fun buildEnvelope(request: SoapObject): SoapSerializationEnvelope {
            return SoapSerializationEnvelope(SoapEnvelope.VER11).apply {
                dotNet = false
                setOutputSoapObject(request)
            }
        }

        val transport = HttpTransportSE(URL, 30000)
        val soapActionCandidates = listOf("$NAMESPACE$METHOD_CREATE_COMPTE", "")
        var lastError: String? = null

        for (soapAction in soapActionCandidates) {
            try {
                // activer le debug pour récupérer request/response raw si nécessaire
                transport.debug = true
                transport.requestDump = null
                transport.responseDump = null

                // Construire la requête simplement : envoyer solde et type comme String
                // formater solde : si c'est un nombre entier, envoyer sans ".0" (ex: 8574 au lieu de 8574.0)
                val soldeStr = if (solde % 1.0 == 0.0) solde.toLong().toString() else solde.toString()
                val request = SoapObject(NAMESPACE, METHOD_CREATE_COMPTE).apply {
                    addProperty("solde", soldeStr)
                    addProperty("type", type.name)
                }
                val envelope = buildEnvelope(request)

                Log.d(TAG, "Calling createCompte with soapAction=[$soapAction]")
                transport.call(soapAction, envelope)

                // Log raw request/response pour diagnostiquer
                try {
                    Log.d(TAG, "requestDump=\n${transport.requestDump}")
                    Log.d(TAG, "responseDump=\n${transport.responseDump}")
                } catch (ignored: Exception) {}

                // Inspect bodyIn for Fault or response
                val body = envelope.bodyIn
                Log.d(TAG, "createCompte bodyIn=$body")

                // Prefer envelope.response when available
                val raw = try { envelope.response } catch (e: Exception) { null }
                Log.d(TAG, "createCompte envelope.response=$raw")

                // If raw indicates success, return success
                if (raw is Boolean && raw) return Pair(true, null)
                if (raw is String && raw.equals("true", ignoreCase = true)) return Pair(true, null)

                // If raw explicitly false or indicates error, prepare message
                if (raw is Boolean && !raw) {
                    lastError = "Service SOAP a retourné false"
                    continue
                }

                // If body is a SoapObject, try to extract faultstring or result fields
                if (body is SoapObject) {
                    // extract typical faultstring
                    try {
                        val fault = body.getPropertySafely("Fault", null)
                        if (fault is SoapObject) {
                            val faultStr = fault.getPropertySafelyAsString("faultstring")
                            if (!faultStr.isNullOrEmpty()) return Pair(false, faultStr)
                        }
                    } catch (ignored: Exception) {}

                    // inspect properties for a result flag or message
                    for (i in 0 until body.propertyCount) {
                        val prop = body.getProperty(i)
                        try {
                            val asSoap = prop as? SoapObject
                            if (asSoap != null) {
                                val res = asSoap.getPropertySafelyAsString("result")
                                if (!res.isNullOrEmpty()) {
                                    if (res.equals("true", ignoreCase = true)) return Pair(true, null)
                                    lastError = res
                                }
                                val msg = asSoap.getPropertySafelyAsString("message")
                                if (!msg.isNullOrEmpty()) lastError = msg
                            } else if (prop is String) {
                                if (prop.equals("true", ignoreCase = true)) return Pair(true, null)
                                if (prop.equals("false", ignoreCase = true)) lastError = "Service retourné false"
                            }
                        } catch (ignored: Exception) {}
                    }

                    // if we reached here and not returned, consider success if no fault detected
                    if (!body.toString().contains("Fault", ignoreCase = true)) return Pair(true, null)
                }

                // fallback: if we didn't detect success, update lastError
                lastError = lastError ?: "Réponse SOAP non reconnue"
            } catch (e: Exception) {
                e.printStackTrace()
                Log.e(TAG, "createCompte attempt with soapAction=$soapAction failed: ${e.message}")
                lastError = e.message ?: "Erreur réseau ou serveur"
            }
        }

        return Pair(false, lastError)
    }

    /**
     * Supprime un compte en fonction de son ID via le service SOAP.
     * @param id Identifiant du compte à supprimer.
     */
    fun deleteCompte(id: Long): Boolean {
        val request = SoapObject(NAMESPACE, METHOD_DELETE_COMPTE).apply {
            addProperty("id", id)
        }
        val envelope = SoapSerializationEnvelope(SoapEnvelope.VER11).apply {
            dotNet = false
            setOutputSoapObject(request)
        }
        val transport = HttpTransportSE(URL, 30000)

        return try {
            transport.call("$NAMESPACE$METHOD_DELETE_COMPTE", envelope)
            val raw = try { envelope.response } catch (e: Exception) { null }
            when (raw) {
                is Boolean -> raw
                is String -> raw.equals("true", ignoreCase = true)
                else -> true
            }
        } catch (e: Exception) {
            e.printStackTrace()
            Log.e(TAG, "deleteCompte failed: ${e.message}")
            false
        }
    }
}
