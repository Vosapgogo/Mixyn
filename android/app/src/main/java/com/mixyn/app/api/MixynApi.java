package com.mixyn.app.api;

import com.mixyn.app.api.dto.AnalyzedDto;
import com.mixyn.app.api.dto.FabricsDto;
import com.mixyn.app.api.dto.AddFriendDto;
import com.mixyn.app.api.dto.AuthResponse;
import com.mixyn.app.api.dto.GoogleRequest;
import com.mixyn.app.api.dto.CalendarDayDto;
import com.mixyn.app.api.dto.ChatDetailDto;
import com.mixyn.app.api.dto.ChatHistoryDto;
import com.mixyn.app.api.dto.SentChatDto;
import com.mixyn.app.api.dto.CityDto;
import com.mixyn.app.api.dto.ColorDto;
import com.mixyn.app.api.dto.ForecastDto;
import com.mixyn.app.api.dto.CheckDto;
import com.mixyn.app.api.dto.FriendsDto;
import com.mixyn.app.api.dto.RecapDto;
import com.mixyn.app.api.dto.ReceivedCheckDto;
import com.mixyn.app.api.dto.GroupDto;
import com.mixyn.app.api.dto.GenerateResult;
import com.mixyn.app.api.dto.ImportDto;
import com.mixyn.app.api.dto.ItemDto;
import com.mixyn.app.api.dto.ItemTypeDto;
import com.mixyn.app.api.dto.ItemUseDto;
import com.mixyn.app.api.dto.LoginRequest;
import com.mixyn.app.api.dto.OutfitDto;
import com.mixyn.app.api.dto.RegisterRequest;
import com.mixyn.app.api.dto.UserDto;
import com.mixyn.app.api.dto.WeatherDto;

import java.util.List;
import java.util.Map;

import okhttp3.MultipartBody;
import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.DELETE;
import retrofit2.http.GET;
import retrofit2.http.Header;
import retrofit2.http.Multipart;
import retrofit2.http.PATCH;
import retrofit2.http.POST;
import retrofit2.http.PUT;
import retrofit2.http.Part;
import retrofit2.http.Path;
import retrofit2.http.Query;

/** Every backend endpoint the app calls. */
public interface MixynApi {

    @POST("api/auth/register")
    Call<AuthResponse> register(@Body RegisterRequest request);

    @POST("api/auth/login")
    Call<AuthResponse> login(@Body LoginRequest request);

    /** Sign in or sign up with a Google token; see GoogleContinueActivity for the 409 answers that ask for more. */
    @POST("api/auth/google")
    Call<AuthResponse> google(@Body GoogleRequest request);

    /** Takes the token explicitly: the app clears its session before this request is sent. */
    @POST("api/auth/logout")
    Call<Void> logout(@Header("Authorization") String bearerToken);

    @GET("api/me")
    Call<UserDto> me();


    /** The whole profile: name, username, city (from the suggestions, with coordinates). */
    @PUT("api/me")
    Call<UserDto> updateProfile(@Body Map<String, Object> profile);

    /** {currentPassword, newPassword}; other phones have to log in again afterwards. */
    @PUT("api/me/password")
    Call<Void> changePassword(@Body Map<String, String> passwords);

    @Multipart
    @POST("api/me/avatar")
    Call<UserDto> uploadAvatar(@Part MultipartBody.Part photo);

    /** The account and everything in it. */
    @DELETE("api/me")
    Call<Void> deleteAccount();

    /** The user's code, friends and the requests waiting for an answer. */
    @GET("api/me/friends")
    Call<FriendsDto> friends();

    /** {code} typed in: asks that person to be friends. */
    @POST("api/me/friends/requests")
    Call<AddFriendDto> requestFriend(@Body Map<String, String> code);

    /** {code} from an invitation link: friends right away. */
    @POST("api/me/friends/invites")
    Call<AddFriendDto> acceptInvite(@Body Map<String, String> code);

    @POST("api/me/friends/{id}/accept")
    Call<Void> acceptFriend(@Path("id") long id);

    /** Declines a request or removes a friend. */
    @DELETE("api/me/friends/{id}")
    Call<Void> removeFriend(@Path("id") long id);

    /** {name, memberIds}: a new group. */
    @POST("api/me/friends/groups")
    Call<GroupDto> createGroup(@Body Map<String, Object> group);

    @PUT("api/me/friends/groups/{id}")
    Call<GroupDto> changeGroup(@Path("id") long id, @Body Map<String, Object> group);

    @Multipart
    @POST("api/me/friends/groups/{id}/photo")
    Call<GroupDto> uploadGroupPhoto(@Path("id") long id, @Part MultipartBody.Part photo);

    @DELETE("api/me/friends/groups/{id}")
    Call<Void> deleteGroup(@Path("id") long id);

    @GET("api/cities")
    Call<List<CityDto>> cities(@Query("q") String query);

    /** Uploads one photo; the backend removes the background and tags it. Can take several seconds. */
    @Multipart
    @POST("api/users/{userId}/items")
    Call<ItemDto> uploadItem(@Path("userId") long userId, @Part MultipartBody.Part photo);

    /** Starts a batch of several photos; an unfinished older one is thrown out. */
    @POST("api/users/{userId}/imports")
    Call<ImportDto> startImport(@Path("userId") long userId);

    /** Queues one photo of the batch. The answer comes at once; the processing goes on. */
    @Multipart
    @POST("api/imports/{importId}/photos")
    Call<ImportDto> addImportPhoto(@Path("importId") long importId, @Part MultipartBody.Part photo);

    @GET("api/imports/{importId}")
    Call<ImportDto> getImport(@Path("importId") long importId);

    /** {"draftIds": [...]}: those pieces go into the wardrobe, the rest of the batch is thrown out. */
    @POST("api/imports/{importId}/accept")
    Call<List<ItemDto>> acceptImport(@Path("importId") long importId, @Body Map<String, Object> choice);

    @DELETE("api/imports/{importId}")
    Call<Void> discardImport(@Path("importId") long importId);

    @GET("api/users/{userId}/items")
    Call<List<ItemDto>> items(@Path("userId") long userId);

    /** Changes only the fields present in the map: type, colors, name, tags, seasons. */
    @PATCH("api/items/{itemId}")
    Call<ItemDto> updateItem(@Path("itemId") long itemId, @Body Map<String, Object> changes);

    /** "Edit photo" → Done; body is {"rotation": 0|90|180|270, "mirror": false, "scale": 50..150}. */
    @POST("api/items/{itemId}/photo")
    Call<ItemDto> editPhoto(@Path("itemId") long itemId, @Body Map<String, Object> edit);

    /** Where an item is worn (saved outfits, calendar days): asked before it is removed. */
    @GET("api/items/{itemId}/use")
    Call<ItemUseDto> itemUse(@Path("itemId") long itemId);

    /** Removes the item from the wardrobe for good, picture included. */
    @DELETE("api/items/{itemId}")
    Call<Void> deleteItem(@Path("itemId") long itemId);

    /**
     * Asks the AI stylist for a look from the user's own items. Body: {"hint": "...", "history": [...],
     * "current": {...}} — all optional; history and current give the stylist its memory of this session.
     */
    @POST("api/users/{userId}/outfits/generate")
    Call<GenerateResult> generateOutfit(@Path("userId") long userId, @Body Map<String, Object> body);

    /** The first message of a new Stylist chat: {message}. The chat is kept on the backend. */
    @POST("api/users/{userId}/chats")
    Call<SentChatDto> startChat(@Path("userId") long userId, @Body Map<String, Object> body);

    /** {message} into a kept chat. */
    @POST("api/users/{userId}/chats/{chatId}/messages")
    Call<SentChatDto> sendMessage(@Path("userId") long userId, @Path("chatId") long chatId,
            @Body Map<String, Object> body);

    @GET("api/users/{userId}/chats")
    Call<ChatHistoryDto> chats(@Path("userId") long userId);

    @GET("api/users/{userId}/chats/{chatId}")
    Call<ChatDetailDto> chat(@Path("userId") long userId, @Path("chatId") long chatId);

    /** {title} */
    @PATCH("api/users/{userId}/chats/{chatId}")
    Call<ChatHistoryDto.Chat> renameChat(@Path("userId") long userId, @Path("chatId") long chatId,
            @Body Map<String, Object> change);

    /** {folderId}; without it the chat leaves its folder. */
    @PUT("api/users/{userId}/chats/{chatId}/folder")
    Call<ChatHistoryDto.Chat> moveChat(@Path("userId") long userId, @Path("chatId") long chatId,
            @Body Map<String, Object> change);

    @DELETE("api/users/{userId}/chats/{chatId}")
    Call<Void> deleteChat(@Path("userId") long userId, @Path("chatId") long chatId);

    /** {name} */
    @POST("api/users/{userId}/chat-folders")
    Call<ChatHistoryDto.Folder> createChatFolder(@Path("userId") long userId, @Body Map<String, Object> folder);

    @PATCH("api/users/{userId}/chat-folders/{folderId}")
    Call<ChatHistoryDto.Folder> renameChatFolder(@Path("userId") long userId, @Path("folderId") long folderId,
            @Body Map<String, Object> folder);

    /** The chats in the folder stay. */
    @DELETE("api/users/{userId}/chat-folders/{folderId}")
    Call<Void> deleteChatFolder(@Path("userId") long userId, @Path("folderId") long folderId);

    /**
     * Saves the outfit on the canvas. Two parts: "picture", the look as a PNG, and "outfit", sent as
     * JSON: {"look": {topId…}, "tags": [...], "seasons": [...], "wornOn": "2026-10-12"}. Only "look" is
     * required; with "wornOn" the new outfit is also put on that day of the calendar.
     */
    @Multipart
    @POST("api/users/{userId}/outfits")
    Call<OutfitDto> saveOutfit(@Path("userId") long userId, @Part MultipartBody.Part picture,
            @Part("outfit") Map<String, Object> outfit);

    /**
     * "Update" after editing a saved outfit on the canvas: the same two parts as saveOutfit (without
     * "wornOn"). The outfit keeps its id and its days in the calendar.
     */
    @Multipart
    @PUT("api/outfits/{outfitId}")
    Call<OutfitDto> replaceOutfit(@Path("outfitId") long outfitId, @Part MultipartBody.Part picture,
            @Part("outfit") Map<String, Object> outfit);

    /** The saved outfits, newest first. */
    @GET("api/users/{userId}/outfits")
    Call<List<OutfitDto>> outfits(@Path("userId") long userId);

    /** Changes only the fields present in the map: tags, seasons. */
    @PATCH("api/outfits/{outfitId}")
    Call<OutfitDto> updateOutfit(@Path("outfitId") long outfitId, @Body Map<String, Object> changes);

    /** Deletes a saved outfit for good, with its picture and its days in the calendar. */
    @DELETE("api/outfits/{outfitId}")
    Call<Void> deleteOutfit(@Path("outfitId") long outfitId);

    /** "Wear it today" on a saved outfit; body is {"outfitId": 5}, the date is like "2026-10-12". */
    @PUT("api/users/{userId}/calendar/{date}")
    Call<CalendarDayDto> wearOutfit(@Path("userId") long userId, @Path("date") String date,
            @Body Map<String, Object> body);

    /** Takes the outfit off a day: a plan is dropped, or a day marked by mistake is cleared. */
    @DELETE("api/users/{userId}/calendar/{date}")
    Call<Void> clearDay(@Path("userId") long userId, @Path("date") String date);

    /** The days between two dates (both included) on which an outfit was worn. */
    @GET("api/users/{userId}/calendar")
    Call<List<CalendarDayDto>> calendar(@Path("userId") long userId, @Query("from") String from,
            @Query("to") String to);

    /** Current weather in the logged-in user's city. */
    @GET("api/me/weather")
    Call<WeatherDto> weather();

    /** Today in detail (wind, humidity, the next hours) and the next 7 days in the logged-in user's city. */
    @GET("api/me/weather/forecast")
    Call<ForecastDto> forecast();

    /** The fixed color palette. */
    @GET("api/item-colors")
    Call<List<ColorDto>> itemColors();

    /** The fixed list of clothing types (Blazer, Jeans…). */
    @GET("api/item-types")
    Call<List<ItemTypeDto>> itemTypes();

    /** The fixed lists of patterns and materials. */
    @GET("api/item-fabrics")
    Call<FabricsDto> itemFabrics();

    /** The AI looks at a few pieces that miss a pattern, material or season. */
    @POST("api/users/{userId}/items/analyze")
    Call<AnalyzedDto> analyzeCloset(@Path("userId") long userId);

    /** A new OutfitCHECK photo; date is the phone's today, e.g. 2026-12-08. */
    @Multipart
    @POST("api/me/checks")
    Call<CheckDto> createCheck(@Part MultipartBody.Part photo, @Query("date") String date);

    /** The user's own OutfitCHECKs from one day to another, oldest first. */
    /** "photo" is the check's photo with the face covered; the pieces appear on the check a little later. */
    @Multipart
    @POST("api/me/checks/{id}/recognize")
    Call<CheckDto> recognizeCheck(@Path("id") long id, @Part MultipartBody.Part photo);

    /** The pieces as the user ticked them: {"itemIds": [3, 8]}. */
    @PUT("api/me/checks/{id}/pieces")
    Call<CheckDto> setCheckPieces(@Path("id") long id, @Body Map<String, Object> pieces);

    /** The pieces that haven't been worn for a month. */
    @GET("api/me/unworn")
    Call<List<ItemDto>> unworn();

    @GET("api/me/checks")
    Call<List<CheckDto>> checks(@Query("from") String from, @Query("to") String to);

    @GET("api/me/checks/{id}")
    Call<CheckDto> check(@Path("id") long id);

    /** Any of {tags, seasons}. */
    @PATCH("api/me/checks/{id}")
    Call<CheckDto> changeCheck(@Path("id") long id, @Body Map<String, Object> change);

    @DELETE("api/me/checks/{id}")
    Call<Void> deleteCheck(@Path("id") long id);

    /** {friendIds} */
    @POST("api/me/checks/{id}/send")
    Call<CheckDto> sendCheck(@Path("id") long id, @Body Map<String, Object> friends);

    /** The last finished month of the user and their friends. */
    @GET("api/me/recap")
    Call<RecapDto> recap();

    @GET("api/me/checks/received")
    Call<List<ReceivedCheckDto>> receivedChecks();

    /** {stars}: 1 to 5. */
    @PUT("api/checks/{id}/rating")
    Call<ReceivedCheckDto> rateCheck(@Path("id") long id, @Body Map<String, Integer> stars);
}
