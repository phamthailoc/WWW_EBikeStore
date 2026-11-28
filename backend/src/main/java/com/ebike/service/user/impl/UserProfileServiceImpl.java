package com.ebike.service.user.impl;

import com.ebike.model.entity.auth.User;
import com.ebike.repository.auth.UserRepository;
import com.ebike.common.constants.PermissionConstants;
import com.ebike.model.entity.user.AddressType;
import com.ebike.model.entity.user.UserAddress;
import com.ebike.model.entity.user.UserPreference;
import com.ebike.repository.user.UserAddressRepository;
import com.ebike.repository.user.UserPreferenceRepository;
import com.ebike.service.user.UserProfileService;
import com.ebike.service.user.UserProfileService.UserAddressRequest;
import com.ebike.service.user.UserProfileService.UserAddressResponse;
import com.ebike.service.user.UserProfileService.UserBasicResponse;
import com.ebike.service.user.UserProfileService.UserPreferenceRequest;
import com.ebike.service.user.UserProfileService.UserPreferenceResponse;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class UserProfileServiceImpl implements UserProfileService {

    private final UserRepository userRepository;
    private final UserAddressRepository userAddressRepository;
    private final UserPreferenceRepository userPreferenceRepository;

    public UserProfileServiceImpl(
        UserRepository userRepository,
        UserAddressRepository userAddressRepository,
        UserPreferenceRepository userPreferenceRepository
    ) {
        this.userRepository = userRepository;
        this.userAddressRepository = userAddressRepository;
        this.userPreferenceRepository = userPreferenceRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public UserBasicResponse getUser(Long userId, Authentication authentication) {
        assertCanAccessUser(userId, authentication);
        return toUserBasicResponse(getUserOrThrow(userId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserAddressResponse> getAddresses(Long userId, Authentication authentication) {
        assertCanAccessUser(userId, authentication);
        validateUser(userId);
        return userAddressRepository.findByUserId(userId).stream()
            .sorted(Comparator.comparing(UserAddress::getId))
            .map(this::toAddressResponse)
            .toList();
    }

    @Override
    @Transactional
    public UserAddressResponse createAddress(Long userId, UserAddressRequest request, Authentication authentication) {
        assertCanAccessUser(userId, authentication, true);
        User user = getUserOrThrow(userId);
        validateAddress(request);
        if (userAddressRepository.findByUserId(userId).size() >= MAX_ADDRESSES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Bạn chỉ lưu được tối đa " + MAX_ADDRESSES + " địa chỉ. Hãy xóa bớt địa chỉ cũ.");
        }

        UserAddress address = new UserAddress();
        address.setUser(user);
        address.setAddressType(parseAddressType(request.addressType()));
        address.setStreet(request.street().trim());
        address.setCity(com.ebike.common.validation.VietnamProvinces.require(request.city().trim()));
        address.setPostalCode(request.postalCode());
        address.setCountry(countryOrDefault(request.country()));
        address.setDefaultAddress(request != null && Boolean.TRUE.equals(request.isDefault()));

        if (Boolean.TRUE.equals(request != null ? request.isDefault() : null)) {
            unsetDefaultAddresses(userId, null);
        }

        return toAddressResponse(userAddressRepository.save(address));
    }

    @Override
    @Transactional
    public UserAddressResponse updateAddress(Long userId, Long addressId, UserAddressRequest request, Authentication authentication) {
        assertCanAccessUser(userId, authentication, true);
        validateUser(userId);
        UserAddress address = userAddressRepository.findByIdAndUserId(addressId, userId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy địa chỉ."));

        validateAddress(request);
        address.setAddressType(parseAddressType(request.addressType()));
        address.setStreet(request.street().trim());
        address.setCity(com.ebike.common.validation.VietnamProvinces.require(request.city().trim()));
        address.setPostalCode(request.postalCode());
        address.setCountry(countryOrDefault(request.country()));
        address.setDefaultAddress(request != null && Boolean.TRUE.equals(request.isDefault()));

        if (Boolean.TRUE.equals(request != null ? request.isDefault() : null)) {
            unsetDefaultAddresses(userId, address.getId());
        }

        return toAddressResponse(userAddressRepository.save(address));
    }

    @Override
    @Transactional
    public void deleteAddress(Long userId, Long addressId, Authentication authentication) {
        assertCanAccessUser(userId, authentication, true);
        validateUser(userId);
        userAddressRepository.findByIdAndUserId(addressId, userId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy địa chỉ."));
        userAddressRepository.deleteByIdAndUserId(addressId, userId);
    }

    private static final int MAX_ADDRESSES = 10;
    private static final int MIN_STREET_LENGTH = 10;

    /** Same minimum as checkout asks for: a house number, street and ward. */
    private void validateAddress(UserAddressRequest request) {
        String street = request == null || request.street() == null ? "" : request.street().trim();
        String city = request == null || request.city() == null ? "" : request.city().trim();
        if (city.isEmpty() || city.length() > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Vui lòng chọn tỉnh/thành phố.");
        }
        com.ebike.common.validation.VietnamProvinces.require(city);
        if (street.length() < MIN_STREET_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Địa chỉ cụ thể quá ngắn. Vui lòng nhập số nhà, tên đường và phường/xã.");
        }
        if (street.length() > 255) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Địa chỉ cụ thể không được vượt quá 255 ký tự.");
        }
    }

    private String countryOrDefault(String country) {
        return country == null || country.isBlank() ? "Việt Nam" : country.trim();
    }

    private void unsetDefaultAddresses(Long userId, Long keepAddressId) {
        List<UserAddress> existingDefaults = userAddressRepository.findByUserIdAndDefaultAddressTrue(userId);
        for (UserAddress existing : existingDefaults) {
            if (keepAddressId == null || !existing.getId().equals(keepAddressId)) {
                existing.setDefaultAddress(false);
            }
        }
        if (!existingDefaults.isEmpty()) {
            userAddressRepository.saveAll(existingDefaults);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public UserPreferenceResponse getPreferences(Long userId, Authentication authentication) {
        assertCanAccessUser(userId, authentication);
        validateUser(userId);
        UserPreference preference = userPreferenceRepository.findByUserId(userId).orElse(null);
        return preference == null
            ? new UserPreferenceResponse(userId, "system", true)
            : toPreferenceResponse(preference);
    }

    @Override
    @Transactional
    public UserPreferenceResponse upsertPreferences(Long userId, UserPreferenceRequest request, Authentication authentication) {
        assertCanAccessUser(userId, authentication, true);
        User user = getUserOrThrow(userId);

        UserPreference preference = userPreferenceRepository.findByUserId(userId)
            .orElseGet(() -> {
                UserPreference created = new UserPreference();
                created.setUser(user);
                return created;
            });

        if (request != null && request.theme() != null && !request.theme().isBlank()) {
            String theme = request.theme().trim().toLowerCase(java.util.Locale.ROOT);
            if (!java.util.List.of("system", "light", "dark").contains(theme)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Giao diện phải là theo thiết bị, sáng hoặc tối.");
            }
            preference.setTheme(theme);
        }
        if (request != null && request.notificationsEnabled() != null) {
            preference.setNotificationsEnabled(request.notificationsEnabled());
        }

        return toPreferenceResponse(userPreferenceRepository.save(preference));
    }

    private User getUserOrThrow(Long userId) {
        if (userId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Thiếu mã người dùng.");
        }
        return userRepository.findById(userId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy người dùng."));
    }

    private void validateUser(Long userId) {
        getUserOrThrow(userId);
    }

    private void assertCanAccessUser(Long userId, Authentication authentication) {
        assertCanAccessUser(userId, authentication, false);
    }

    /**
     * The owner may always read and change their own data. Another person's data needs user:view to read and user:manage to write, and the
     * account of an administrator is hidden (404) from anyone who is not an administrator themselves.
     */
    private void assertCanAccessUser(Long userId, Authentication authentication, boolean write) {
        if (authentication == null || authentication.getName() == null || authentication.getName().isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Bạn cần đăng nhập.");
        }
        User caller = userRepository.findByUsername(authentication.getName())
            .or(() -> userRepository.findByEmail(authentication.getName()))
            .orElse(null);
        boolean canWrite = hasAuthority(authentication, PermissionConstants.UserManagement.USER_MANAGE);
        boolean canRead = canWrite || hasAuthority(authentication, PermissionConstants.UserManagement.USER_VIEW);
        if (caller != null && caller.getId() != null && caller.getId().equals(userId)) {
            return;
        }
        if (caller == null && !canRead) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Không tìm thấy tài khoản đang đăng nhập.");
        }
        if (!canRead) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Bạn chỉ xem được thông tin của chính mình.");
        }
        if (write && !canWrite) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Bạn không có quyền sửa thông tin của người dùng khác.");
        }
        if (userId != null && !isAdministrator(authentication)) {
            userRepository.findById(userId).ifPresent(target -> {
                if (target.getRoles() != null && target.getRoles().stream()
                    .anyMatch(role -> "ADMIN".equals(role.getName()) || "SUPER_ADMIN".equals(role.getName()))) {
                    throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy người dùng.");
                }
            });
        }
    }

    private static boolean hasAuthority(Authentication authentication, String name) {
        return authentication.getAuthorities().stream().anyMatch(a -> name.equals(a.getAuthority()));
    }

    private static boolean isAdministrator(Authentication authentication) {
        return hasAuthority(authentication, "ROLE_ADMIN") || hasAuthority(authentication, "ROLE_SUPER_ADMIN");
    }

    private User getAuthenticatedUser(Authentication authentication) {
        if (authentication == null || authentication.getName() == null || authentication.getName().isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Bạn cần đăng nhập.");
        }
        return userRepository.findByUsername(authentication.getName())
            .or(() -> userRepository.findByEmail(authentication.getName()))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Không tìm thấy tài khoản đang đăng nhập."));
    }

    private AddressType parseAddressType(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return AddressType.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Loại địa chỉ không hợp lệ (BILLING hoặc SHIPPING).");
        }
    }

    private UserBasicResponse toUserBasicResponse(User user) {
        return new UserBasicResponse(
            user.getId(),
            user.getUsername(),
            user.getEmail(),
            user.getFirstName(),
            user.getLastName(),
            user.getActive(),
            user.getVerified()
        );
    }

    private UserAddressResponse toAddressResponse(UserAddress address) {
        return new UserAddressResponse(
            address.getId(),
            address.getUser().getId(),
            address.getAddressType() == null ? null : address.getAddressType().name(),
            address.getStreet(),
            address.getCity(),
            address.getPostalCode(),
            address.getCountry(),
            address.getDefaultAddress()
        );
    }

    private UserPreferenceResponse toPreferenceResponse(UserPreference preference) {
        return new UserPreferenceResponse(
            preference.getUser().getId(),
            preference.getTheme(),
            preference.getNotificationsEnabled()
        );
    }

}
