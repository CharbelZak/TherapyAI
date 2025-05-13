# database/cosmos.py
from azure.cosmos import CosmosClient, PartitionKey
from datetime import datetime
import os
from dotenv import load_dotenv
load_dotenv()

COSMOS_URI = os.getenv("COSMOS_URI")
COSMOS_KEY = os.getenv("COSMOS_KEY")

# Cosmos client setup
client = CosmosClient(os.getenv("COSMOS_URI"), credential =os.getenv("COSMOS_KEY"))
database = client.get_database_client("therapydb")

# Containers
patients_container = database.get_container_client("patients")
therapists_container = database.get_container_client("therapists")
refresh_tokens_container = database.get_container_client("refresh_tokens")
reset_tokens_container = database.get_container_client("reset_tokens")
sessions_container = database.get_container_client("sessions")
processed_data_container = database.get_container_client("processed_data")

def get_user_by_id(user_id):
    query = "SELECT * FROM c WHERE c.id=@id"
    params = [{"name": "@id", "value": user_id}]

    # First search in the therapists container
    items = list(therapists_container.query_items(query=query, parameters=params, enable_cross_partition_query=True))
    if items:
        return items[0]

    # If not found, then search in the patients container
    items = list(patients_container.query_items(query=query, parameters=params, enable_cross_partition_query=True))
    if items:
        return items[0]

    return None


#def get_user_by_id(user_id):
#    query = "SELECT * FROM c WHERE c.id=@id"
#    params = [{"name": "@id", "value": user_id}]

    # Search both containers (patients and therapists)
#    for container in [patients_container, therapists_container]:
#        items = list(container.query_items(query=query, parameters=params, enable_cross_partition_query=True))
#        if items:
#            return items[0]
#    return None


def store_refresh_token(user_id, refresh_token):
    token_data = {
        "id": user_id,  # One token per user
        "user_id": user_id,
        "token": refresh_token,
        "type": "refresh",
        "issued_at": datetime.utcnow().isoformat(),
        "ttl": 86400  # Optional: only works if TTL is enabled on container
    }
    refresh_tokens_container.upsert_item(token_data)


def get_refresh_token_by_user_id(user_id):
    query = "SELECT * FROM c WHERE c.user_id=@user_id"
    params = [{"name": "@user_id", "value": user_id}]
    items = list(refresh_tokens_container.query_items(query=query, parameters=params, enable_cross_partition_query=True))
    return items[0] if items else None


def get_user_by_email(email):
    for container in [patients_container, therapists_container]:
        try:
            query = "SELECT * FROM c WHERE c.email=@email"
            params = [{"name": "@email", "value": email}]
            items = list(container.query_items(
                query=query,
                parameters=params,
                enable_cross_partition_query=True
            ))

            # Log the email for debugging purposes
            print(f"Queried email: {email}, Found items: {len(items)}")

            if items:
                return items[0]  # Return the first result if any are found
        except Exception as e:
            print(f"Error querying container: {str(e)}")  # Log any errors during the query

    # If no user found in any container, return None
    print(f"No user found with email: {email}")  # Log that the user wasn't found
    return None


def update_user_password(user_id, new_password):
    for container in [database.get_container_client("patients"), database.get_container_client("therapists")]:
        query = "SELECT * FROM c WHERE c.id=@id"
        params = [{"name": "@id", "value": user_id}]
        items = list(container.query_items(query=query, parameters=params, enable_cross_partition_query=True))
        if items:
            user_doc = items[0]
            user_doc["password"] = new_password
            container.replace_item(user_doc["id"], user_doc)
            return True
    return False


password_resets_container = database.get_container_client("password_resets")

# Store a password reset token document
def store_password_reset_token(email, token, expiry_time):
    reset_tokens_container.upsert_item({
        "id": token,          # <== ID matches the Partition Key
        "token": token,       # <== Required for query later
        "email": email,
        "expires_at": expiry_time
    })

# Retrieve token record by its token value
def get_password_reset_by_token(token):
    query = "SELECT * FROM c WHERE c.token=@token"
    params = [{"name": "@token", "value": token}]
    items = list(reset_tokens_container.query_items(
        query=query,
        parameters=params,
        enable_cross_partition_query=True
    ))
    return items[0] if items else None



def delete_reset_token(token):
    query = "SELECT * FROM c WHERE c.token=@token"
    params = [{"name": "@token", "value": token}]
    items = list(reset_tokens_container.query_items(query=query, parameters=params, enable_cross_partition_query=True))
    if items:
        item_id = items[0]["id"]
        partition_key = items[0]["token"]  # assuming token is PK
        reset_tokens_container.delete_item(item=item_id, partition_key=partition_key)


def get_reset_token(token):
    query = "SELECT * FROM c WHERE c.token=@token"
    params = [{"name": "@token", "value": token}]
    items = list(reset_tokens_container.query_items(
        query=query,
        parameters=params,
        enable_cross_partition_query=True
    ))
    return items[0] if items else None


# Get the 'devices' container
devices_container = database.get_container_client("devices")


def register_device(user_id, token, platform, user_type):
    try:
        # Check if the device already exists for the given user_id
        query = "SELECT * FROM c WHERE c.user_id=@user_id"
        params = [{"name": "@user_id", "value": user_id}]
        items = list(devices_container.query_items(query=query, parameters=params, enable_cross_partition_query=True))

        # If device already exists, return failure with a proper error response
        if items:
            print("[REGISTER DEVICE] Device already registered for this user.")

        # Create the device document with the user data and FCM token
        device_doc = {
            "id": user_id,  # Required by Cosmos DB
            "user_id": user_id,
            "token": token,
            "platform": platform,
            "user_type": user_type
        }

        # Upsert the device document into the Cosmos DB container with partition key
        response = devices_container.upsert_item(device_doc)
        print(f"[REGISTER DEVICE] Device registered successfully: {response}")
        return True  # Indicate success

    except Exception as e:
        print(f"[REGISTER DEVICE] Error: {str(e)}")







# Function to unregister a device
def unregister_device(user_id):
    try:
        # Query to find the device for the user_id
        query = f"SELECT * FROM c WHERE c.user_id = '{user_id}'"
        devices = list(devices_container.query_items(query=query, enable_cross_partition_query=True))

        if devices:
            # Delete the device item for the given user_id
            device_to_delete = devices[0]  # Since we assume 1 device per user
            devices_container.delete_item(item=device_to_delete, partition_key=user_id)
            print(f"Device for user {user_id} unregistered successfully.")
            return True  # Successfully deleted the device
        else:
            print(f"[UNREGISTER DEVICE] No device found for user_id: {user_id}")
            return False  # No device found for the user

    except Exception as e:
        print(f"[UNREGISTER DEVICE] Error: {str(e)}")
        return False  # Indicate failure


def search_patients_by_query(query):
    try:
        sql_query = """
            SELECT c.id, c.userFullName AS fullName, c.email, c.dateOfBirth, c.pictureUrl
            FROM c
            WHERE CONTAINS(c.userFullName, @query) OR CONTAINS(c.id, @query)
        """
        params = [{"name": "@query", "value": query}]
        results = list(patients_container.query_items(
            query=sql_query,
            parameters=params,
            enable_cross_partition_query=True
        ))
        return results
    except Exception as e:
        print(f"[COSMOS SEARCH] Error: {str(e)}")
        return []




def get_sessions_for_user(user_id, user_type):
    try:
        # Search by role (patient or therapist)
        if user_type == "PATIENT":
            query = "SELECT * FROM c WHERE c.patient_id = @uid"
        else:
            query = "SELECT * FROM c WHERE c.therapist_id = @uid"

        params = [{"name": "@uid", "value": user_id}]
        sessions = list(sessions_container.query_items(
            query=query,
            parameters=params,
            enable_cross_partition_query=True
        ))

        # Format each session into SessionSummaryResponse format
        session_summaries = []
        for s in sessions:
            summary = {
                "id": s.get("id"),
                "patientId": s.get("patient_id"),
                "patientName": s.get("patient_name"),
                "therapistId": s.get("therapist_id"),
                "therapistName": s.get("therapist_name"),
                "title": s.get("title"),
                "date": s.get("session_date"),
                "descriptionPreview": s.get("descriptionPreview"),
                "positive": s.get("positive", 0.0),
                "neutral": s.get("neutral", 0.0),
                "negative": s.get("negative", 0.0)
            }
            session_summaries.append(summary)

        return session_summaries

    except Exception as e:
        print(f"[COSMOS SESSION QUERY] Error: {str(e)}")
        return []


def search_sessions_by_query(therapist_id, query):
    try:
        # Search only sessions belonging to this therapist
        sql = """
        SELECT * FROM c
        WHERE c.therapist_id = @tid AND (
            CONTAINS(c.patient_name, @q) OR
            CONTAINS(c.title, @q) OR
            CONTAINS(c.descriptionPreview, @q)
        )
        """
        params = [
            {"name": "@tid", "value": therapist_id},
            {"name": "@q", "value": query}
        ]
        sessions = list(sessions_container.query_items(
            query=sql,
            parameters=params,
            enable_cross_partition_query=True
        ))
        clean_sessions = [
            {k: v for k, v in s.items() if not k.startswith("_")} for s in sessions
        ]
        return clean_sessions

    except Exception as e:
        print(f"[COSMOS SESSION SEARCH] Error: {str(e)}")
        return []


def get_session_by_id(session_id):
    try:
        query = "SELECT * FROM c WHERE c.id = @id"
        params = [{"name": "@id", "value": session_id}]
        results = list(sessions_container.query_items(
            query=query,
            parameters=params,
            enable_cross_partition_query=True
        ))
        return results[0] if results else None
    except Exception as e:
        print(f"[GET SESSION BY ID] Error: {str(e)}")
        return None


