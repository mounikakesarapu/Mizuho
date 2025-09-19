package com.example.mizuho

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.microsoft.identity.client.IAccount
import com.microsoft.identity.client.IPublicClientApplication
import com.microsoft.identity.client.ISingleAccountPublicClientApplication
import com.microsoft.identity.client.PublicClientApplication
import com.microsoft.identity.client.exception.MsalException

class Splash_Screen : AppCompatActivity() {

    private var mSingleAccountApp: ISingleAccountPublicClientApplication? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash_screen)
        PublicClientApplication.createSingleAccountPublicClientApplication(
            this.applicationContext,
            R.raw.auth_config_singleaccount,
            object : IPublicClientApplication.ISingleAccountApplicationCreatedListener {
                override fun onCreated(application: ISingleAccountPublicClientApplication) {
                    mSingleAccountApp = application
                    checkSignedInAccount()
                }

                override fun onError(exception: MsalException) {
                    goToLoginScreen()
                }
            }
        )
    }

    private fun checkSignedInAccount() {
        mSingleAccountApp?.getCurrentAccountAsync(object: ISingleAccountPublicClientApplication.CurrentAccountCallback {
            override fun onAccountLoaded(activeAccount: IAccount?) {
                if (activeAccount != null) {
                    goToNextScreen()
                } else {
                    goToLoginScreen()
                }
            }

            override fun onAccountChanged(priorAccount: IAccount?, currentAccount: IAccount?) {
                if (currentAccount != null) {
                    goToNextScreen()
                } else {
                    goToLoginScreen()
                }
            }

            override fun onError(exception: MsalException) {
                goToLoginScreen()
            }
        })
    }
    private fun goToNextScreen() {
        val intent = Intent(this, BinIdentification::class.java)
        startActivity(intent)
        finish()
    }

    private fun goToLoginScreen() {
        val intent = Intent(this, LoginScreen::class.java)
        startActivity(intent)
        finish()
    }
}