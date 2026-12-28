package com.cotx.app.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cotx.app.data.model.User
import com.cotx.app.data.repository.AuthRepository
import com.cotx.app.util.AuthErrorReporting
import com.cotx.app.util.DebugErrorInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface AuthUiState {
    object Idle : AuthUiState
    object Loading : AuthUiState
    data class Success(val user: User) : AuthUiState
    /**
     * @param debugInfo Yalnızca debug derlemede dolu gelir (bkz. AuthErrorReporting); dolu olduğunda ekranda ham hata pop-up'ı (tam exception
     *   sınıf adı + mesaj + stack trace kopyalama) gösterilir. Yayından önce kaldırın.
     */
    data class Error(val message: String, val debugInfo: DebugErrorInfo? = null) : AuthUiState
}

/** Uygulama açılırken oturumun durumu; READY olduğunda currentUser boşsa oturum yoktur */
enum class StartupState { LOADING, READY, FAILED }

class AuthViewModel(
    private val repository: AuthRepository = AuthRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow<AuthUiState>(AuthUiState.Idle)
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    private val _currentUser = MutableStateFlow<User?>(null)
    val currentUser: StateFlow<User?> = _currentUser.asStateFlow()

    private val _startupState = MutableStateFlow(StartupState.LOADING)
    val startupState: StateFlow<StartupState> = _startupState.asStateFlow()

    init {
        loadSession()
    }

    /** Açılış: önce telefonda kayıtlı profille hemen aç, sonra güncelini sunucudan al */
    fun loadSession() {
        if (repository.currentUser == null) {
            _startupState.value = StartupState.READY
            return
        }
        _startupState.value = StartupState.LOADING
        viewModelScope.launch {
            // Rolü boş kayıt eski olabilir; rol seçim ekranını yanlışlıkla açmamak için sunucu beklenir
            repository.getCachedUserProfile().getOrNull()
                ?.takeIf { it.uid.isNotEmpty() && it.role.isNotEmpty() }
                ?.let { cached ->
                    _currentUser.value = cached
                    _startupState.value = StartupState.READY
                }
            checkCurrentUser()
        }
    }

    fun checkCurrentUser() {
        viewModelScope.launch {
            repository.getCurrentUserProfile().onSuccess { user ->
                _currentUser.value = user
                if (user != null) {
                    _uiState.value = AuthUiState.Success(user)
                }
                _startupState.value = StartupState.READY
            }.onFailure { error ->
                Log.w("AuthViewModel", "Profil yüklenemedi", error)
                // Oturum açık ama profil hiç okunamadı: giriş ekranı yerine "Tekrar dene" gösterilir
                if (_startupState.value == StartupState.LOADING) _startupState.value = StartupState.FAILED
            }
        }
    }

    fun login(email: String, pass: String) {
        if (email.isBlank() || pass.isBlank()) {
            _uiState.value = AuthUiState.Error("Lütfen e-posta ve şifrenizi girin.")
            return
        }

        viewModelScope.launch {
            _uiState.value = AuthUiState.Loading
            repository.loginUser(email, pass)
                .onSuccess { user ->
                    _currentUser.value = user
                    _uiState.value = AuthUiState.Success(user)
                }
                .onFailure { error ->
                    _uiState.value = AuthUiState.Error(error.localizedMessage ?: "Giriş başarısız oldu.")
                }
        }
    }

    fun loginWithGoogle(idToken: String, context: android.content.Context? = null) {
        viewModelScope.launch {
            _uiState.value = AuthUiState.Loading
            repository.loginWithGoogle(idToken)
                .onSuccess { user ->
                    _currentUser.value = user
                    _uiState.value = AuthUiState.Success(user)
                }
                .onFailure { error ->
                    val debugInfo = AuthErrorReporting.debugInfoOrNull(error, context)
                    debugInfo?.let { Log.e("AuthViewModel", it.fullLogcatText) }
                    _uiState.value = AuthUiState.Error(
                        AuthErrorReporting.userMessage(error, AuthErrorReporting.GENERIC_GOOGLE_LOGIN_ERROR),
                        debugInfo
                    )
                }
        }
    }

    fun register(
        email: String,
        pass: String,
        displayName: String,
        field: String,
        targetUniversity: String,
        targetMajor: String,
        gradeLevel: String
    ) {
        if (email.isBlank() || pass.isBlank() || displayName.isBlank()) {
            _uiState.value = AuthUiState.Error("Lütfen tüm zorunlu alanları doldurun.")
            return
        }

        viewModelScope.launch {
            _uiState.value = AuthUiState.Loading
            repository.registerUser(
                email = email,
                pass = pass,
                displayName = displayName,
                field = field,
                targetUniversity = targetUniversity,
                targetMajor = targetMajor,
                gradeLevel = gradeLevel
            ).onSuccess { user ->
                _currentUser.value = user
                _uiState.value = AuthUiState.Success(user)
            }.onFailure { error ->
                _uiState.value = AuthUiState.Error(error.localizedMessage ?: "Kayıt başarısız oldu.")
            }
        }
    }

    fun updateExamType(examType: String) {
        val uid = _currentUser.value?.uid ?: return
        viewModelScope.launch {
            repository.updateExamType(uid, examType).onSuccess {
                val updatedUser = _currentUser.value?.copy(examType = examType)
                _currentUser.value = updatedUser
                if (updatedUser != null) {
                    _uiState.value = AuthUiState.Success(updatedUser)
                }
            }
        }
    }

    fun chooseStudentRole(onSuccess: () -> Unit = {}, onError: (String) -> Unit = {}) {
        val uid = _currentUser.value?.uid ?: return
        viewModelScope.launch {
            repository.setStudentRole(uid).onSuccess {
                val updatedUser = _currentUser.value?.copy(role = User.ROLE_STUDENT)
                _currentUser.value = updatedUser
                if (updatedUser != null) _uiState.value = AuthUiState.Success(updatedUser)
                onSuccess()
            }.onFailure { error ->
                Log.e("AuthViewModel", "chooseStudentRole failed", error)
                onError(error.localizedMessage ?: "Seçim kaydedilemedi. Lütfen tekrar dene.")
            }
        }
    }

    /**
     * Öğretmen başvurusu (rol henüz seçilmediyse) veya öğretmen bilgilerinin düzenlenmesi.
     */
    fun saveTeacherProfile(
        context: android.content.Context,
        university: String,
        department: String,
        subjects: List<String>,
        examTypes: List<String>,
        publicSchedule: Boolean,
        documentUri: android.net.Uri?,
        displayName: String,
        about: String,
        socialLinks: Map<String, String>,
        photoUri: android.net.Uri?,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val current = _currentUser.value ?: return
        viewModelScope.launch {
            repository.saveTeacherProfile(
                context = context,
                uid = current.uid,
                university = university,
                department = department,
                subjects = subjects,
                examTypes = examTypes,
                publicSchedule = publicSchedule,
                documentUri = documentUri,
                setRole = current.role.isEmpty(),
                displayName = displayName,
                about = about,
                socialLinks = socialLinks,
                photoUri = photoUri
            ).onSuccess { updatedUser ->
                _currentUser.value = updatedUser
                _uiState.value = AuthUiState.Success(updatedUser)
                onSuccess()
            }.onFailure { error ->
                Log.e("AuthViewModel", "saveTeacherProfile failed", error)
                onError(error.localizedMessage ?: "Bilgiler kaydedilemedi. Lütfen tekrar dene.")
            }
        }
    }

    suspend fun hasTeacherDocument(): Boolean {
        val user = _currentUser.value ?: return false
        // Onaydan 30 gün sonra belge silinir; kontrol öğretmen Panel'i / bilgilerini açtığında yapılır
        repository.deleteTeacherDocumentIfExpired(user)
        return repository.hasTeacherDocument(user.uid).getOrDefault(false)
    }

    fun uploadTeacherDocument(
        context: android.content.Context,
        documentUri: android.net.Uri,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val uid = _currentUser.value?.uid ?: return
        viewModelScope.launch {
            repository.uploadTeacherDocument(context, uid, documentUri)
                .onSuccess { onSuccess() }
                .onFailure { error ->
                    Log.e("AuthViewModel", "uploadTeacherDocument failed", error)
                    onError(error.localizedMessage ?: "Belge yüklenemedi. Lütfen tekrar dene.")
                }
        }
    }

    /** Onay durumunu (teacherVerified) yeniden okumak için profili tazeler */
    fun refreshCurrentUser() = checkCurrentUser()

    fun updateProfile(
        context: android.content.Context,
        displayName: String,
        bio: String,
        field: String,
        examType: String,
        targetUniversity: String,
        targetMajor: String,
        visibleBadges: List<String> = emptyList(),
        imageUri: android.net.Uri? = null,
        onSuccess: () -> Unit = {},
        onError: () -> Unit = {}
    ) {
        val uid = _currentUser.value?.uid ?: return
        viewModelScope.launch {
            _uiState.value = AuthUiState.Loading
            repository.updateUserProfile(
                context = context,
                uid = uid,
                displayName = displayName,
                bio = bio,
                field = field,
                examType = examType,
                targetUniversity = targetUniversity,
                targetMajor = targetMajor,
                visibleBadges = visibleBadges,
                imageUri = imageUri
            ).onSuccess { updatedUser ->
                _currentUser.value = updatedUser
                _uiState.value = AuthUiState.Success(updatedUser)
                onSuccess()
            }.onFailure { error ->
                _uiState.value = AuthUiState.Error(error.localizedMessage ?: "Profil güncellenemedi.")
                onError()
            }
        }
    }

    fun deleteAccount(onSuccess: () -> Unit) {
        val uid = _currentUser.value?.uid ?: return
        viewModelScope.launch {
            _uiState.value = AuthUiState.Loading
            repository.deleteUserAccount(uid).onSuccess {
                _currentUser.value = null
                _uiState.value = AuthUiState.Idle
                onSuccess()
            }.onFailure { error ->
                _uiState.value = AuthUiState.Error(error.localizedMessage ?: "Hesap silinirken bir hata oluştu.")
            }
        }
    }

    fun setError(message: String, debugInfo: DebugErrorInfo? = null) {
        _uiState.value = AuthUiState.Error(message, debugInfo)
    }

    fun resetState() {
        _uiState.value = AuthUiState.Idle
    }

    fun logout() {
        repository.logout()
        _currentUser.value = null
        _startupState.value = StartupState.READY
        _uiState.value = AuthUiState.Idle
    }
}
