#auth/routes.py
from flask import Blueprint, request, jsonify, current_app
from werkzeug.security import check_password_hash, generate_password_hash
from flask_jwt_extended import jwt_required, get_jwt_identity
import jwt
import datetime
import os
from database.cosmos import get_user_by_email, store_refresh_token, get_refresh_token_by_user_id
from database.cosmos import get_user_by_id, update_user_password
from auth.utils import verify_password, hash_password
from database.cosmos import get_user_by_email, store_password_reset_token
from auth.utils import generate_reset_token, get_token_expiry
from database.cosmos import (
    get_reset_token,
    delete_reset_token,
    patients_container,
    therapists_container
)
from config import JWT_SECRET_KEY
import bcrypt

auth_bp = Blueprint('auth', __name__)


# Add this route to your existing auth_bp blueprint
@auth_bp.route('/protected', methods=['GET'])
@jwt_required()  # This decorator ensures that the route is protected by JWT authentication
def protected():
    # Get the identity of the current user (email or user_id, depending on your setup)
    current_user = get_jwt_identity()

    # Respond with a message that includes the current user's email or user_id
    return jsonify({
        "message": "Access granted to protected resource.",
        "current_user": current_user
    }), 200


@auth_bp.route('/login', methods=['POST'])
def login():
    try:
        data = request.get_json()  # Ensure the request is in JSON format

        # Validate request body format
        if not data or not data.get("email") or not data.get("password"):
            return jsonify({"error": "Invalid request format. Email and password are required."}), 400

        email = data.get("email")
        password = data.get("password")  # Use password from the request

        # Get user from database
        user = get_user_by_email(email)

        # Debugging: Print the stored hash and the entered password for comparison
        if user:
            current_app.logger.info(f"Stored Hash: {user['password']}")  # Log the stored password hash
            current_app.logger.info(f"Entered Password: {password}")   # Log the entered password

        # Password verification
        if user and verify_password(password, user["password"]):  # Use bcrypt to verify password
            # Create Access Token (short-lived)
            access_token = jwt.encode({
                "sub": user["id"],
                "email": email,
                "exp": datetime.datetime.utcnow() + datetime.timedelta(minutes=30),
                "type": "access",
                "user_id": user["id"]
            }, JWT_SECRET_KEY, algorithm="HS256")

            # Create Refresh Token (longer expiry)
            refresh_token = jwt.encode({
                "sub": user["id"],
                "email": email,
                "exp": datetime.datetime.utcnow() + datetime.timedelta(days=1),
                "type": "refresh",
                "user_id": user["id"]  # Pass user ID for token refresh process
            }, JWT_SECRET_KEY, algorithm="HS256")

            # Store refresh token in DB for future use
            store_refresh_token(user["id"], refresh_token)

            # Respond with token and user details
            return jsonify({
                "token": access_token, 
                "refreshToken": refresh_token, 
                "userId": user["id"],
                "userFullName": user.get("userFullName", user.get("fullName", "")), # Ensure correct DB key
                "userType": user.get("type", "PATIENT"),
                "dateOfBirth": user.get("dateOfBirth", "")
            }), 200

        # If invalid credentials
        return jsonify({"error": "Invalid credentials"}), 401

    except Exception as e:
        current_app.logger.error(f"[ERROR] {str(e)}")
        return jsonify({"error": "Internal Server Error"}), 500



refresh_bp = Blueprint('refresh_bp', __name__)

@refresh_bp.route('/refresh', methods=['POST'])
def refresh_token():
    try:
        data = request.get_json()

        # Check if refresh token is provided
        incoming_token = data.get("refreshToken")
        if not incoming_token:
            return jsonify({"error": "Refresh token is required"}), 400

        # Decode the refresh token
        payload = jwt.decode(incoming_token, JWT_SECRET_KEY, algorithms=["HS256"])

        # Ensure the token type is "refresh"
        if payload.get("type") != "refresh":
            return jsonify({"error": "Invalid token type"}), 400

        user_id = payload.get("user_id")
        stored_token_doc = get_refresh_token_by_user_id(user_id)

        # Check if the stored refresh token matches the incoming token
        if not stored_token_doc or stored_token_doc.get("token") != incoming_token:
            return jsonify({"error": "Refresh token mismatch or not found"}), 401

        # Generate a new access token (short expiry)
        access_token = jwt.encode({
            "sub": user_id,
            "user_id": user_id,
            "exp": datetime.datetime.utcnow() + datetime.timedelta(minutes=15),  # Short expiration
            "type": "access"
        }, JWT_SECRET_KEY, algorithm="HS256")

        # Optionally, generate a new refresh token (if desired, return it)
        new_refresh_token = jwt.encode({
            "sub": user_id,
            "user_id": user_id,
            "exp": datetime.datetime.utcnow() + datetime.timedelta(days=1),  # Longer expiration
            "type": "refresh"
        }, JWT_SECRET_KEY, algorithm="HS256")

        # Return the new tokens and optional expiresIn
        return jsonify({
            "accessToken": access_token,
            "refreshToken": new_refresh_token,  # Optionally return new refresh token
            "expiresIn": 3600  # Optional expiry time for the access token (in seconds)
        }), 200

    except jwt.ExpiredSignatureError:
        return jsonify({"error": "Refresh token expired"}), 401
    except jwt.InvalidTokenError:
        return jsonify({"error": "Invalid refresh token"}), 401
    except Exception as e:
        # Catch unexpected errors and return a 500 Internal Server Error
        current_app.logger.error(f"[ERROR] {str(e)}")
        return jsonify({"error": "Internal Server Error"}), 500




@auth_bp.route("/forgot-password", methods=["POST"])
def forgot_password():
    try:
        email = request.args.get("email")  # Get the email from query parameters
        if not email:
            return jsonify({"error": "Email is required"}), 400  # Handle missing email

        user = get_user_by_email(email)  # Check if user exists in the database

        if not user:
            # If email is not found, return a 404 error indicating that the email is not registered
            return jsonify({
                "error": "Email address not registered."
            }), 404  # 404 Not Found for non-registered email

        # Generate reset token and expiry
        token = generate_reset_token()  # Generate a secure token
        expiry = get_token_expiry()  # Set expiry time for the token (default: 1 hour)

        # Store the reset token in the database
        store_password_reset_token(email=email, token=token, expiry_time=expiry)

        # Mock email sending (replace with actual email logic later)
        reset_link = f"https://yourfrontend.com/reset-password?token={token}"

        # For now, print the reset link for testing purposes (when email feature is implemented)
        current_app.logger.info(f"[DEV] Password reset link for {email}: {reset_link}")  # For testing, remove in production

        return jsonify({
            "success": True,
            "message": "If this email exists, a reset link has been sent."
        }), 200

    except Exception as e:
        # If any exception occurs, return a 500 Internal Server Error
        current_app.logger.error(f"[ERROR] {str(e)}")  # Log the error (for development or future logging purposes)
        return jsonify({
            "error": "Server-side error. Please try again later."
        }), 500  # Internal Server Error


@auth_bp.route("/change-password", methods=["POST"])
@jwt_required()  # Ensures the user is logged in with a valid session token
def change_password():
    try:
        data = request.get_json()

        # Extract new password and security token from request
        token_sec = data.get("tokenSec")
        new_password = data.get("newPassword")

        if not token_sec or not new_password:
            return jsonify({"error": "Missing password fields or security token"}), 400

        # Lookup reset token in the database
        reset_doc = get_reset_token(token_sec)  # Function to check if the reset token exists
        if not reset_doc:
            return jsonify({"error": "Invalid or expired token"}), 401  # Token is invalid or expired

        # Check if the reset token has expired
        expires_at = datetime.fromisoformat(reset_doc.get("expires_at"))
        if datetime.utcnow() > expires_at:
            return jsonify({"error": "Token has expired"}), 401  # Expired token

        user_id = reset_doc.get("user_id")
        user = get_user_by_id(user_id)
        if not user:
            return jsonify({"error": "User not found"}), 404  # User not found in the database

        # Hash new password
        hashed_new_password = hash_password(new_password)

        # Update user's password in the correct database container (patients or therapists)
        container = patients_container if user.get("type") == "patient" else therapists_container
        user["password"] = hashed_new_password
        container.replace_item(item=user["id"], body=user)  # Update the password in the database

        # Delete the reset token (optional: this can also be kept if you'd like to prevent reuse)
        delete_reset_token(token_sec)

        return jsonify({"success": True, "message": "Password changed successfully."}), 200

    except Exception as e:
        # If any exception occurs, return a 500 Internal Server Error
        current_app.logger.error(f"[ERROR] {str(e)}")  # Log the error (for development or future logging purposes)
        return jsonify({
            "error": "Server-side error. Please try again later."
        }), 500  # Internal Server Error


@auth_bp.route("/reset-password", methods=["POST"])
def reset_password():
    data = request.get_json()
    token = data.get("token")
    new_password = data.get("new_password")

    if not token or not new_password:
        return jsonify({"error": "Token and new password are required"}), 400

    # Lookup reset token
    reset_doc = get_reset_token(token)
    if not reset_doc:
        return jsonify({"error": "Invalid or expired token"}), 400

    # Check expiration
    expires_at = datetime.fromisoformat(reset_doc.get("expires_at"))
    if datetime.utcnow() > expires_at:
        return jsonify({"error": "Token has expired"}), 400

    user_id = reset_doc.get("user_id")
    user = get_user_by_id(user_id)
    if not user:
        return jsonify({"error": "User not found"}), 404

    # Hash new password and update
    hashed = hash_password(new_password)
    user["password"] = hashed

    # Write update to correct container
    container = patients_container if user.get("type") == "patient" else therapists_container
    container.replace_item(item=user["id"], body=user)

    # Delete reset token
    delete_reset_token(token)

    return jsonify({"message": "Password has been reset successfully"}), 200
