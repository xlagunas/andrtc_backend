package cat.xlagunas.andrtc.user

import cat.xlagunas.andrtc.user.UserNotFoundException
import cat.xlagunas.andrtc.user.UserConverter
import cat.xlagunas.andrtc.user.UserDto
import cat.xlagunas.andrtc.user.UserRepository
import cat.xlagunas.andrtc.user.UserService
import cat.xlagunas.andrtc.user.UserServiceImpl

import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Mock
import org.mockito.MockitoAnnotations

import org.assertj.core.api.Assertions.assertThat
import org.mockito.ArgumentMatchers
import org.mockito.ArgumentMatchers.anyLong
import org.mockito.Mockito.`when`

class UserServiceImplTest {
    @Mock
    private lateinit var userRepository: UserRepository
    private lateinit var userService: UserService

    @BeforeEach
    @Throws(Exception::class)
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        userService = UserServiceImpl(userRepository)
    }

    @Test
    @Throws(UserNotFoundException::class)
    fun givenExistingUser_whenFindUser_thenReturnUser() {
        val userDto = UserDto.Builder()
                .username("aUsername")
                .password("aPassword")
                .firstname("aFirstName")
                .lastname("aSecondName")
                .email("anEmail@direction.com")
                .build()
        `when`<User>(userRepository.findUser(ArgumentMatchers.anyLong())).thenReturn(UserConverter.convert(userDto))

        val responseDto = userService.findUser(10)

        assertThat(responseDto).isEqualToComparingFieldByField(userDto)
    }

    @Test
    @Throws(UserNotFoundException::class)
    fun givenNonExistingUser_whenFindUser_thenThrowException() {
        `when`<User>(userRepository.findUser(ArgumentMatchers.anyLong()))
                .thenThrow(UserNotFoundException("User not found on db", RuntimeException()))

        assertThrows<UserNotFoundException> { userService.findUser(10) }
    }

    @Test
    @Throws(Exception::class)
    fun searchByUsername() {
    }

    @Test
    @Throws(Exception::class)
    fun createUser() {
    }

    @Test
    @Throws(Exception::class)
    fun updatePassword() {
    }

    @Test
    @Throws(Exception::class)
    fun updateProfilePicture() {
    }

}