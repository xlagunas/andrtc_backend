package cat.xlagunas.andrtc.user

import com.fasterxml.jackson.annotation.JsonIgnore
import com.fasterxml.jackson.annotation.JsonSetter
import com.fasterxml.jackson.databind.annotation.JsonDeserialize
import com.fasterxml.jackson.databind.annotation.JsonPOJOBuilder
import org.springframework.security.core.GrantedAuthority
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.userdetails.UserDetails
import java.time.Instant

@JsonDeserialize(builder = UserDto.Builder::class)
data class UserDto(
    @JvmField val id: Long = 0,
    @JvmField val username: String? = null,
    @JvmField val firstname: String? = null,
    @JvmField val lastname: String? = null,
    @JvmField @JsonIgnore val password: String? = null,
    @JvmField val email: String? = null,
    @JvmField val profilePic: String? = null,
    @JvmField @JsonIgnore val passwordUpdate: Instant? = null
) : UserDetails {

    @JsonIgnore
    override fun getAuthorities(): Collection<GrantedAuthority> =
        listOf(SimpleGrantedAuthority("ROLE_USER"))

    @JsonIgnore
    override fun getPassword(): String? = password

    override fun getUsername(): String? = username

    @JsonIgnore
    override fun isAccountNonExpired(): Boolean = true

    @JsonIgnore
    override fun isAccountNonLocked(): Boolean = true

    @JsonIgnore
    override fun isCredentialsNonExpired(): Boolean = true

    @JsonIgnore
    override fun isEnabled(): Boolean = true

    @JsonPOJOBuilder(buildMethodName = "build")
    class Builder {
        private var id: Long = 0
        private var username: String? = null
        private var firstname: String? = null
        private var lastname: String? = null
        private var password: String? = null
        private var profilePic: String? = null
        private var email: String? = null
        private var passwordUpdate: Instant? = null

        @JsonSetter(value = "id")
        fun id(id: Long) = apply { this.id = id }

        @JsonSetter(value = "username")
        fun username(username: String?) = apply { this.username = username }

        @JsonSetter(value = "firstname")
        fun firstname(firstname: String?) = apply { this.firstname = firstname }

        @JsonSetter(value = "email")
        fun email(email: String?) = apply { this.email = email }

        @JsonSetter(value = "lastname")
        fun lastname(lastname: String?) = apply { this.lastname = lastname }

        @JsonSetter(value = "password")
        fun password(password: String?) = apply { this.password = password }

        @JsonSetter(value = "profilePic")
        fun profilePic(profilePic: String?) = apply { this.profilePic = profilePic }

        fun passwordUpdate(date: Instant?) = apply { this.passwordUpdate = date }

        fun build(): UserDto = UserDto(
            id = id,
            username = username,
            firstname = firstname,
            lastname = lastname,
            password = password,
            email = email,
            profilePic = profilePic,
            passwordUpdate = passwordUpdate
        )
    }
}
