package ma.projet.soapclient

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.ViewGroup
import android.os.Bundle
import android.widget.RadioButton
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.button.MaterialButton
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ma.projet.soapclient.adapter.CompteAdapter
import ma.projet.soapclient.beans.TypeCompte
import ma.projet.soapclient.ws.Service

class MainActivity : AppCompatActivity() {
    private lateinit var recyclerView: RecyclerView
    private lateinit var btnAdd: FloatingActionButton
    private val adapter = CompteAdapter()
    private val service = Service()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        initViews()
        setupRecyclerView()
        setupListeners()
        loadComptes()
    }

    /**
     * Initialise les vues.
     */
    private fun initViews() {
        recyclerView = findViewById(R.id.recyclerView)
        btnAdd = findViewById(R.id.fabAdd)
    }

    /**
     * Configure le RecyclerView.
     */
    private fun setupRecyclerView() {
        recyclerView.layoutManager = LinearLayoutManager(this)
        recyclerView.adapter = adapter

        adapter.onDeleteClick = { compte ->
            MaterialAlertDialogBuilder(this)
                .setTitle("Supprimer le compte")
                .setMessage("Voulez-vous vraiment supprimer ce compte ?")
                .setPositiveButton("Supprimer") { _, _ ->
                    lifecycleScope.launch(Dispatchers.IO) {
                        val success = service.deleteCompte(compte.id!!)
                        withContext(Dispatchers.Main) {
                            if (success) {
                                adapter.removeCompte(compte)
                                Toast.makeText(this@MainActivity, "Compte supprimé.", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(this@MainActivity, "Erreur lors de la suppression.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
                .setNegativeButton("Annuler", null)
                .show()
        }
    }

    /**
     * Configure les listeners.
     */
    private fun setupListeners() {
        btnAdd.setOnClickListener { showAddCompteDialog() }
    }

    /**
     * Affiche la boîte de dialogue pour ajouter un compte.
     */
    private fun showAddCompteDialog() {
        val dialogView = layoutInflater.inflate(R.layout.popup, null)

        // Crée le dialog avec la vue personnalisée mais sans boutons par défaut
        val dialog = MaterialAlertDialogBuilder(this)
            .setView(dialogView)
            .create()

        // Rendre la fenêtre du dialog transparente pour n'afficher que la vue personnalisée
        dialog.setOnShowListener {
            dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            // Ajuster la largeur si nécessaire (par ex. match_parent avec marges)
            dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        // Trouve les boutons définis dans popup.xml
        val btnCancel = dialogView.findViewById<MaterialButton>(R.id.btnCancel)
        val btnAddDialog = dialogView.findViewById<MaterialButton>(R.id.btnAdd)
        val etSolde = dialogView.findViewById<TextInputEditText>(R.id.etSolde)
        val radioCourant = dialogView.findViewById<RadioButton>(R.id.radioCourant)

        // Setup listeners pour les boutons personnalisés
        btnCancel.setOnClickListener {
            dialog.dismiss()
        }

        btnAddDialog.setOnClickListener {
            val solde = etSolde.text.toString().toDoubleOrNull() ?: 0.0
            val type = if (radioCourant.isChecked) TypeCompte.COURANT else TypeCompte.EPARGNE

            // Lance la création en background
            lifecycleScope.launch(Dispatchers.IO) {
                val (success, message) = service.createCompte(solde, type)
                withContext(Dispatchers.Main) {
                    if (success) {
                        Toast.makeText(this@MainActivity, "Compte ajouté.", Toast.LENGTH_SHORT).show()
                        loadComptes()
                        dialog.dismiss()
                    } else {
                        // Affiche message d'erreur détaillé si présent
                        val msg = message ?: "Erreur lors de l'ajout. Vérifiez le service ou la connexion réseau."
                        // Afficher un dialog d'erreur détaillé
                        MaterialAlertDialogBuilder(this@MainActivity)
                            .setTitle("Erreur")
                            .setMessage(msg)
                            .setPositiveButton("OK", null)
                            .setNegativeButton("Réessayer") { _, _ ->
                                // Rouvrir le dialog d'ajout
                                dialog.dismiss()
                                showAddCompteDialog()
                            }
                            .show()
                    }
                }
            }
        }

        dialog.show()
    }

    /**
     * Charge la liste des comptes depuis le service SOAP.
     */
    private fun loadComptes() {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val comptes = service.getComptes()
                withContext(Dispatchers.Main) {
                    if (comptes.isNotEmpty()) {
                        adapter.updateComptes(comptes)
                    } else {
                        Toast.makeText(this@MainActivity, "Aucun compte trouvé.", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@MainActivity, "Erreur: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}