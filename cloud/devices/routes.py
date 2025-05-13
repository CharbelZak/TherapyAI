# devices/routes.py

from flask import Blueprint, request, jsonify
from flask_jwt_extended import jwt_required, get_jwt_identity
from database.cosmos import register_device, unregister_device

devices_bp = Blueprint("devices", __name__)


@devices_bp.route("/devices/register", methods=["POST"])
@jwt_required()  # Ensure the user is authenticated using JWT
def register_device_route():
    try:
        # Get the request data
        data = request.get_json()

        # Extract relevant fields
        token = data.get("token")  # Firebase device token
        platform = data.get("platform")  # Device platform (e.g., "android" or "ios")
        user_id = data.get("user_id")  # Unique user identifier
        user_type = data.get("user_type")  # User type (e.g., "PATIENT", "THERAPIST")

        # Validate input
        if not token or not platform or not user_id or not user_type:
            return jsonify({"error": "token, platform, user_id, and user_type are required"}), 400  # 400 Bad Request

        # Ensure the token is registered for the correct user
        current_user = get_jwt_identity()  # Get user ID from JWT token

        if current_user != user_id:
            return jsonify({"error": "User ID mismatch"}), 403  # 403 Forbidden: User trying to register a device for another user

        # Call the function to register the device in the database
        device_registered = register_device(user_id=user_id, token=token, platform=platform, user_type=user_type)

        if not device_registered:
            return jsonify({"error": "Database error while registering the device."}), 500  # 500 Internal Server Error

        # Return a success response with no content (204)
        return '', 204  # 204 No Content

    except Exception as e:
        # General error handling, log the error if needed
        print(f"Error: {str(e)}")
        return jsonify({"error": "Internal server error."}), 500  # 500 Internal Server Error





@devices_bp.route("/devices/unregister/<user_id>", methods=["POST"])
@jwt_required()  # Ensure the user is authenticated using JWT
def unregister_device_route(user_id):
    try:
        # Get the current authenticated user's ID from the JWT token
        current_user = get_jwt_identity()

        # Ensure the user is trying to unregister their own device, not someone else's
        if current_user != user_id:
            return jsonify({"error": "Forbidden: You cannot unregister devices for another user."}), 403

        # Attempt to unregister the device from the database
        device = unregister_device(user_id)

        if not device:
            return jsonify({"error": "User ID not found or device does not exist."}), 404  # If user doesn't exist or has no device

        # Return a success response (204 No Content)
        return '', 204  # No content response as per the requirements

    except Exception as e:
        # Handle any unexpected errors
        print(f"Error: {str(e)}")  # Log the error (you can change this to your preferred logging mechanism)
        return jsonify({"error": "Internal server error."}), 500  # Return 500 Internal Server Error

