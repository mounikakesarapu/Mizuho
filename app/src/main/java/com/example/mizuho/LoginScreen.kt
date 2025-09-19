package com.example.mizuho

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Base64
import android.util.Log
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContentProviderCompat.requireContext
import androidx.databinding.DataBindingUtil
import com.example.mizuho.databinding.ActivityLoginScreenBinding
import com.microsoft.identity.client.AuthenticationCallback
import com.microsoft.identity.client.IAccount
import com.microsoft.identity.client.IAuthenticationResult
import com.microsoft.identity.client.IPublicClientApplication
import com.microsoft.identity.client.ISingleAccountPublicClientApplication
import com.microsoft.identity.client.PublicClientApplication
import com.microsoft.identity.client.exception.MsalException
import java.security.MessageDigest
import java.security.NoSuchAlgorithmException

class LoginScreen : AppCompatActivity() {

    private lateinit var binding: ActivityLoginScreenBinding
    private var mSingleAccountApp: ISingleAccountPublicClientApplication? = null
    private val SCOPES = arrayOf("api://e2d6549e-f6fe-4398-895f-1b79d5bee3fa/.default")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = DataBindingUtil.setContentView(this,R.layout.activity_login_screen)
        hash()
        PublicClientApplication.createSingleAccountPublicClientApplication(
            this.applicationContext,
            R.raw.auth_config_singleaccount,
            object : IPublicClientApplication.ISingleAccountApplicationCreatedListener {
                override fun onCreated(application: ISingleAccountPublicClientApplication) {
                    mSingleAccountApp = application
                    // Continue with authentication logic
                    println("Success ")
                }

                override fun onError(exception: MsalException) {
                    println("Error $exception")
                }
            }
        )
        binding.signinbtn.setOnClickListener {
            signIn()
        }


    }

    private fun hash() {
        try {
            val info = packageManager.getPackageInfo(
                "com.example.mizuho",
                PackageManager.GET_SIGNATURES
            )
            for (signature in info.signatures!!) {
                val md = MessageDigest.getInstance("SHA")
                md.update(signature.toByteArray())
                Log.d(
                    "KeyHash", "KeyHash:" + Base64.encodeToString(
                        md.digest(),
                        Base64.DEFAULT
                    )
                )
            }
        } catch (e: PackageManager.NameNotFoundException) {
        } catch (e: NoSuchAlgorithmException) {
        }
    }

    private fun signIn() {
        println("mSingleAccountApp $mSingleAccountApp")
        mSingleAccountApp?.signIn(this, null, SCOPES, getAuthCallback())
    }

    private fun getAuthCallback(): AuthenticationCallback {
        return object : AuthenticationCallback {
            override fun onSuccess(authenticationResult: IAuthenticationResult) {
                val accessToken = authenticationResult.accessToken
                Log.d("MSAL", "Access token: $accessToken")
                saveToken(accessToken, "ACCESS_TOKEN")
                val idToken = authenticationResult.accessToken
               // fetchUserProfile()
                if (idToken != null) {
                    saveToken(idToken, "ID_TOKEN")
                }
                val i: Intent = Intent(this@LoginScreen, BinIdentification::class.java)
                startActivity(i)

                // TODO: Use the token to call Microsoft Graph or other services
            }

            override fun onError(exception: MsalException) {
                Log.e("MSAL", "Authentication failed: ${exception.message}")
                Toast.makeText(this@LoginScreen, "${exception.message}", Toast.LENGTH_SHORT).show()
                val i: Intent = Intent(this@LoginScreen, BinIdentification::class.java)
                startActivity(i)
            }

            override fun onCancel() {
                Log.d("MSAL", "User cancelled login.")
            }
        }
    }
    private fun saveToken(token: String, key: String) {
        val sharedPrefs = getSharedPreferences("my_app_prefs", MODE_PRIVATE)
        with(sharedPrefs.edit()) {
            putString(key, token)
            apply()
        }
    }
    fun fetchUserProfile() {
        val retrofit = RetrofitClient.getRetrofit { getAccessToken() }
        val service = retrofit.create(Retrofit::class.java)

        val call = service.getMe()
        call.enqueue(object : retrofit2.Callback<GraphUser> {
            override fun onResponse(call: retrofit2.Call<GraphUser>, response: retrofit2.Response<GraphUser>) {
                if (response.isSuccessful) {
                    val user = response.body()
                    // user.id, user.displayName, etc
                    Log.d("GraphUser", "User ID: ${user?.id}")
                } else {
                    Log.e("GraphUser", "Response error: ${response.code()} ${response.errorBody()?.string()}")
                }
            }

            override fun onFailure(call: retrofit2.Call<GraphUser>, t: Throwable) {
                Log.e("GraphUser", "Network error", t)
            }
        })
    }
    fun getAccessToken(): String? {
        val sharedPref = getSharedPreferences("my_app_prefs", MODE_PRIVATE)
        return sharedPref.getString("ACCESS_TOKEN", null)
    }
    }

